package dev.supreme.shelfmark.api;

import java.time.LocalDate;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Body of {@code POST /api/admin/harvest}. Every field is optional; omitted fields fall back
 * to the configured defaults.
 *
 * @param set an OAI-PMH setSpec, for example {@code col_1969.1_2887}
 */
public record HarvestRequest(
		@Size(max = 100) @Pattern(regexp = "[A-Za-z0-9_.:\\-]+", message = "must be a valid OAI-PMH setSpec") String set,
		LocalDate from,
		LocalDate until,
		@Min(1) @Max(5000) Integer maxRecords) {

	@AssertTrue(message = "from must not be after until")
	public boolean isDateRangeOrdered() {
		return this.from == null || this.until == null || !this.from.isAfter(this.until);
	}

}
