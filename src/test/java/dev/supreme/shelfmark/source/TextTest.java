package dev.supreme.shelfmark.source;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class TextTest {

	@Test
	void decodesTheFiveXmlEntities() {
		assertThat(Text.decodeEntities("Texas A&amp;M, Gig &apos;Em, &quot;Aggies&quot;, &lt;b&gt;"))
			.isEqualTo("Texas A&M, Gig 'Em, \"Aggies\", <b>");
	}

	@Test
	void decodesDecimalAndHexadecimalReferences() {
		assertThat(Text.decodeEntities("caf&#233; caf&#xE9; caf&#XE9; 1990&#x2013;1995 &#128218;"))
			.isEqualTo("caf\u00E9 caf\u00E9 caf\u00E9 1990\u20131995 \uD83D\uDCDA");
	}

	@Test
	void decodesHtmlNamedEntities() {
		assertThat(Text.decodeEntities("Jos&eacute; 1990&ndash;1995")).isEqualTo("Jos\u00E9 1990\u20131995");
	}

	@Test
	void decodesOneLevelOnly() {
		assertThat(Text.decodeEntities("Write &amp;amp; for &amp; and &amp;lt; for &lt;"))
			.isEqualTo("Write &amp; for & and &lt; for <");
	}

	@Test
	void leavesAmpersandsThatAreNotReferencesAlone() {
		assertThat(Text.decodeEntities("AT&T, R & D, tools &c., Tom &amp Jerry, &unknownname; &; &#;"))
			.isEqualTo("AT&T, R & D, tools &c., Tom &amp Jerry, &unknownname; &; &#;");
	}

	@Test
	void leavesReferencesToCharactersXmlForbidsAlone() {
		assertThat(Text.decodeEntities("a&#0;b &#x1; &#xD800; &#x110000; &#xFFFE;"))
			.isEqualTo("a&#0;b &#x1; &#xD800; &#x110000; &#xFFFE;");
	}

	@Test
	void passesNullAndPlainTextThrough() {
		assertThat(Text.decodeEntities(null)).isNull();
		assertThat(Text.decodeEntities("Galveston Bay")).isEqualTo("Galveston Bay");
	}

}
