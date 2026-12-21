package dev.supreme.shelfmark.harvest;

import java.time.LocalDate;

/**
 * Selective-harvesting arguments for the first ListRecords request. Later pages carry only
 * the resumption token, as the protocol requires.
 */
public record HarvestRequestParameters(String metadataPrefix, String set, LocalDate from, LocalDate until) {

}
