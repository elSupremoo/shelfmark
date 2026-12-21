package dev.supreme.shelfmark.harvest;

import java.io.ByteArrayInputStream;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLStreamConstants;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamReader;

import org.springframework.web.client.RestClient;
import org.springframework.web.util.UriBuilder;

import dev.supreme.shelfmark.source.Text;

/**
 * Minimal OAI-PMH 2.0 client for the ListRecords verb with the {@code oai_dc} format.
 * Responses are read with StAX, with DTDs and external entities disabled.
 */
public class OaiPmhClient {

	static final String OAI_NS = "http://www.openarchives.org/OAI/2.0/";

	static final String DC_NS = "http://purl.org/dc/elements/1.1/";

	private final RestClient client;

	private final XMLInputFactory xmlFactory;

	public OaiPmhClient(RestClient client) {
		this.client = client;
		this.xmlFactory = XMLInputFactory.newFactory();
		this.xmlFactory.setProperty(XMLInputFactory.SUPPORT_DTD, false);
		this.xmlFactory.setProperty(XMLInputFactory.IS_SUPPORTING_EXTERNAL_ENTITIES, false);
		this.xmlFactory.setProperty(XMLInputFactory.IS_NAMESPACE_AWARE, true);
	}

	public OaiPage listRecords(HarvestRequestParameters parameters) {
		return fetch(builder -> {
			builder.queryParam("verb", "ListRecords").queryParam("metadataPrefix", parameters.metadataPrefix());
			if (parameters.set() != null && !parameters.set().isBlank()) {
				builder.queryParam("set", "{set}");
			}
			if (parameters.from() != null) {
				builder.queryParam("from", parameters.from().toString());
			}
			if (parameters.until() != null) {
				builder.queryParam("until", parameters.until().toString());
			}
			return parameters.set() != null && !parameters.set().isBlank() ? builder.build(parameters.set())
					: builder.build();
		});
	}

	public OaiPage resume(String resumptionToken) {
		return fetch(builder -> builder.queryParam("verb", "ListRecords")
			.queryParam("resumptionToken", "{token}")
			.build(resumptionToken));
	}

	private OaiPage fetch(java.util.function.Function<UriBuilder, java.net.URI> uri) {
		byte[] body;
		try {
			body = this.client.get().uri(uri).retrieve().body(byte[].class);
		}
		catch (RuntimeException ex) {
			throw new OaiPmhException("OAI-PMH request failed: " + ex.getMessage(), ex);
		}
		if (body == null || body.length == 0) {
			throw new OaiPmhException(null, "Empty OAI-PMH response");
		}
		return parse(body);
	}

	OaiPage parse(byte[] body) {
		List<OaiRecord> records = new ArrayList<>();
		String token = null;
		long completeListSize = -1;
		XMLStreamReader xml = null;
		try {
			xml = this.xmlFactory.createXMLStreamReader(new ByteArrayInputStream(body));
			while (xml.hasNext()) {
				if (xml.next() != XMLStreamConstants.START_ELEMENT || !OAI_NS.equals(xml.getNamespaceURI())) {
					continue;
				}
				switch (xml.getLocalName()) {
					case "error" -> {
						String code = xml.getAttributeValue(null, "code");
						String message = xml.getElementText();
						if ("noRecordsMatch".equals(code)) {
							return OaiPage.empty();
						}
						throw new OaiPmhException(code, Text.clean(message));
					}
					case "record" -> records.add(readRecord(xml));
					case "resumptionToken" -> {
						String size = xml.getAttributeValue(null, "completeListSize");
						completeListSize = parseLong(size);
						token = Text.clean(xml.getElementText());
					}
					default -> {
					}
				}
			}
		}
		catch (XMLStreamException ex) {
			throw new OaiPmhException("Could not parse OAI-PMH response", ex);
		}
		finally {
			close(xml);
		}
		return new OaiPage(records, token, completeListSize);
	}

	private static OaiRecord readRecord(XMLStreamReader xml) throws XMLStreamException {
		String identifier = null;
		String datestamp = null;
		boolean deleted = false;
		List<String> setSpecs = new ArrayList<>();
		Map<String, List<String>> dc = new LinkedHashMap<>();
		int depth = 1;
		while (depth > 0 && xml.hasNext()) {
			int event = xml.next();
			if (event == XMLStreamConstants.END_ELEMENT) {
				depth--;
				continue;
			}
			if (event != XMLStreamConstants.START_ELEMENT) {
				continue;
			}
			String ns = xml.getNamespaceURI();
			String name = xml.getLocalName();
			if (OAI_NS.equals(ns) && "header".equals(name)) {
				deleted = "deleted".equals(xml.getAttributeValue(null, "status"));
				depth++;
			}
			else if (OAI_NS.equals(ns) && "identifier".equals(name)) {
				identifier = Text.clean(xml.getElementText());
			}
			else if (OAI_NS.equals(ns) && "datestamp".equals(name)) {
				datestamp = Text.clean(xml.getElementText());
			}
			else if (OAI_NS.equals(ns) && "setSpec".equals(name)) {
				String spec = Text.clean(xml.getElementText());
				if (spec != null) {
					setSpecs.add(spec);
				}
			}
			else if (DC_NS.equals(ns)) {
				String value = Text.clean(xml.getElementText());
				if (value != null) {
					dc.computeIfAbsent(name, k -> new ArrayList<>()).add(value);
				}
			}
			else {
				depth++;
			}
		}
		if (identifier == null) {
			throw new OaiPmhException(null, "Record without an identifier");
		}
		return new OaiRecord(identifier, datestamp, deleted, setSpecs, dc);
	}

	private static long parseLong(String value) {
		try {
			return value == null ? -1 : Long.parseLong(value.trim());
		}
		catch (NumberFormatException ex) {
			return -1;
		}
	}

	private static void close(XMLStreamReader xml) {
		if (xml != null) {
			try {
				xml.close();
			}
			catch (XMLStreamException ignored) {
				// nothing useful to do; the stream is in memory
			}
		}
	}

}
