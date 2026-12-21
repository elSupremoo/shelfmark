package dev.supreme.shelfmark.source;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class IsbnTest {

	@Test
	void convertsIsbn10ToIsbn13() {
		assertThat(Isbn.toIsbn13("0471963569")).contains("9780471963561");
		assertThat(Isbn.toIsbn13("0-691-18161-6")).contains("9780691181615");
	}

	@Test
	void acceptsIsbn10WithXCheckDigit() {
		assertThat(Isbn.toIsbn13("080442957X")).contains("9780804429573");
	}

	@Test
	void keepsValidIsbn13AndIgnoresQualifiers() {
		assertThat(Isbn.toIsbn13("9780367548421 (hbk.)")).contains("9780367548421");
		assertThat(Isbn.toIsbn13("ISBN 978-0-367-53471-4")).contains("9780367534714");
	}

	@Test
	void rejectsBadChecksumsAndNonIsbns() {
		assertThat(Isbn.toIsbn13("0471963568")).isEmpty();
		assertThat(Isbn.toIsbn13("9780367548422")).isEmpty();
		assertThat(Isbn.toIsbn13("0037-3028")).isEmpty();
		assertThat(Isbn.toIsbn13("ESL-IE-85-05-87")).isEmpty();
		assertThat(Isbn.toIsbn13(null)).isEmpty();
	}

}
