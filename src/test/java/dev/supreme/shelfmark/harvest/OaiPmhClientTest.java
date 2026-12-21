package dev.supreme.shelfmark.harvest;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;

import dev.supreme.shelfmark.Fixtures;

class OaiPmhClientTest {

	private final OaiPmhClient client = new OaiPmhClient(RestClient.create());

	@Test
	void theParserResolvesOneLevelOfXmlEscaping() {
		List<OaiRecord> records = this.client.parse(Fixtures.bytes("oai/listrecords-escaped.xml")).records();

		// Escaped once on the wire: the parser alone yields the real characters.
		assertThat(records.get(2).values("title")).containsExactly("Gig 'Em, \"AT&T\" <2012> caf\u00E9 notes");
		// Escaped twice on the wire, as OAKTrust sends it: one level is still left after parsing.
		assertThat(records.get(0).values("title")).containsExactly("Gig &apos;Em Week Open House 2012 Food");
		assertThat(records.get(0).values("publisher")).containsExactly("Texas A &amp; M University. Libraries");
	}

}
