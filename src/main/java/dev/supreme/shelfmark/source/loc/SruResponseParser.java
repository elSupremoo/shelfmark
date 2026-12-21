package dev.supreme.shelfmark.source.loc;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import javax.xml.transform.OutputKeys;
import javax.xml.transform.Transformer;
import javax.xml.transform.TransformerException;
import javax.xml.transform.TransformerFactory;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamResult;

import org.marc4j.MarcXmlReader;
import org.marc4j.marc.Record;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;
import org.xml.sax.SAXException;

/**
 * Reads an SRU searchRetrieve response whose records are MARCXML. The SRU envelope is parsed
 * with a hardened DOM parser; each embedded {@code <record>} is then handed to marc4j as its
 * own MARCXML collection. Passing the whole envelope to marc4j would not work because the SRU
 * {@code <zs:record>} wrapper has the same local name as the MARC record element.
 */
public final class SruResponseParser {

	static final String MARCXML_NS = "http://www.loc.gov/MARC21/slim";

	private static final String SRU_NS = "http://www.loc.gov/zing/srw/";

	private static final String DIAGNOSTIC_NS = "http://www.loc.gov/zing/srw/diagnostic/";

	public record SruResult(long numberOfRecords, List<Record> records) {
	}

	public SruResult parse(byte[] body) {
		Document document = parseSecurely(body);
		if (document.getElementsByTagNameNS(DIAGNOSTIC_NS, "diagnostic").getLength() > 0) {
			String message = firstText(document, DIAGNOSTIC_NS, "message");
			throw new SruException("SRU diagnostic: "
					+ (message != null ? message : firstText(document, DIAGNOSTIC_NS, "uri")));
		}
		long total = parseLong(firstText(document, SRU_NS, "numberOfRecords"));
		NodeList marcRecords = document.getElementsByTagNameNS(MARCXML_NS, "record");
		List<Record> records = new ArrayList<>(marcRecords.getLength());
		if (marcRecords.getLength() > 0) {
			MarcXmlReader reader = new MarcXmlReader(new ByteArrayInputStream(asCollection(marcRecords)));
			while (reader.hasNext()) {
				records.add(reader.next());
			}
		}
		return new SruResult(total, records);
	}

	private static Document parseSecurely(byte[] body) {
		try {
			DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
			factory.setNamespaceAware(true);
			factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
			factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
			factory.setXIncludeAware(false);
			factory.setExpandEntityReferences(false);
			DocumentBuilder builder = factory.newDocumentBuilder();
			builder.setErrorHandler(null);
			return builder.parse(new ByteArrayInputStream(body));
		}
		catch (ParserConfigurationException | SAXException | IOException ex) {
			throw new SruException("Could not parse SRU response", ex);
		}
	}

	private static byte[] asCollection(NodeList marcRecords) {
		try {
			TransformerFactory factory = TransformerFactory.newInstance();
			factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
			Transformer transformer = factory.newTransformer();
			transformer.setOutputProperty(OutputKeys.OMIT_XML_DECLARATION, "yes");
			transformer.setOutputProperty(OutputKeys.ENCODING, "UTF-8");
			ByteArrayOutputStream out = new ByteArrayOutputStream();
			out.writeBytes(("<?xml version=\"1.0\" encoding=\"UTF-8\"?><collection xmlns=\"" + MARCXML_NS + "\">")
				.getBytes(StandardCharsets.UTF_8));
			for (int i = 0; i < marcRecords.getLength(); i++) {
				transformer.transform(new DOMSource(marcRecords.item(i)), new StreamResult(out));
			}
			out.writeBytes("</collection>".getBytes(StandardCharsets.UTF_8));
			return out.toByteArray();
		}
		catch (TransformerException ex) {
			throw new SruException("Could not extract MARC records from SRU response", ex);
		}
	}

	private static String firstText(Document document, String namespace, String localName) {
		NodeList nodes = document.getElementsByTagNameNS(namespace, localName);
		if (nodes.getLength() == 0) {
			return null;
		}
		String text = ((Element) nodes.item(0)).getTextContent();
		return text == null || text.isBlank() ? null : text.trim();
	}

	private static long parseLong(String value) {
		if (value == null) {
			return -1;
		}
		try {
			return Long.parseLong(value);
		}
		catch (NumberFormatException ex) {
			return -1;
		}
	}

	public static class SruException extends RuntimeException {

		public SruException(String message) {
			super(message);
		}

		public SruException(String message, Throwable cause) {
			super(message, cause);
		}

	}

}
