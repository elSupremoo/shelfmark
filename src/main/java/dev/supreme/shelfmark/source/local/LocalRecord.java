package dev.supreme.shelfmark.source.local;

import java.time.Instant;
import java.util.List;

import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** A Dublin Core record harvested over OAI-PMH and kept in the local index. */
@Entity
@Table(name = "local_record")
public class LocalRecord {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(name = "oai_identifier", nullable = false, unique = true, length = 255)
	private String oaiIdentifier;

	@Column(name = "datestamp")
	private Instant datestamp;

	@Column(name = "title", nullable = false, length = 2000)
	private String title;

	@Convert(converter = StringListConverter.class)
	@Column(name = "creators", length = 4000)
	private List<String> creators = List.of();

	@Convert(converter = StringListConverter.class)
	@Column(name = "subjects", length = 4000)
	private List<String> subjects = List.of();

	@Column(name = "description", length = 10000)
	private String description;

	@Column(name = "publisher", length = 1000)
	private String publisher;

	@Column(name = "issued", length = 64)
	private String issued;

	@Column(name = "issued_year")
	private Integer issuedYear;

	@Column(name = "resource_type", length = 255)
	private String resourceType;

	@Column(name = "url", length = 1000)
	private String url;

	@Convert(converter = StringListConverter.class)
	@Column(name = "isbns", length = 1000)
	private List<String> isbns = List.of();

	@Convert(converter = StringListConverter.class)
	@Column(name = "set_specs", length = 2000)
	private List<String> setSpecs = List.of();

	@Column(name = "harvested_at", nullable = false)
	private Instant harvestedAt;

	protected LocalRecord() {
	}

	public LocalRecord(String oaiIdentifier) {
		this.oaiIdentifier = oaiIdentifier;
	}

	public Long getId() {
		return this.id;
	}

	public String getOaiIdentifier() {
		return this.oaiIdentifier;
	}

	public Instant getDatestamp() {
		return this.datestamp;
	}

	public void setDatestamp(Instant datestamp) {
		this.datestamp = datestamp;
	}

	public String getTitle() {
		return this.title;
	}

	public void setTitle(String title) {
		this.title = title;
	}

	public List<String> getCreators() {
		return this.creators;
	}

	public void setCreators(List<String> creators) {
		this.creators = creators;
	}

	public List<String> getSubjects() {
		return this.subjects;
	}

	public void setSubjects(List<String> subjects) {
		this.subjects = subjects;
	}

	public String getDescription() {
		return this.description;
	}

	public void setDescription(String description) {
		this.description = description;
	}

	public String getPublisher() {
		return this.publisher;
	}

	public void setPublisher(String publisher) {
		this.publisher = publisher;
	}

	public String getIssued() {
		return this.issued;
	}

	public void setIssued(String issued) {
		this.issued = issued;
	}

	public Integer getIssuedYear() {
		return this.issuedYear;
	}

	public void setIssuedYear(Integer issuedYear) {
		this.issuedYear = issuedYear;
	}

	public String getResourceType() {
		return this.resourceType;
	}

	public void setResourceType(String resourceType) {
		this.resourceType = resourceType;
	}

	public String getUrl() {
		return this.url;
	}

	public void setUrl(String url) {
		this.url = url;
	}

	public List<String> getIsbns() {
		return this.isbns;
	}

	public void setIsbns(List<String> isbns) {
		this.isbns = isbns;
	}

	public List<String> getSetSpecs() {
		return this.setSpecs;
	}

	public void setSetSpecs(List<String> setSpecs) {
		this.setSpecs = setSpecs;
	}

	public Instant getHarvestedAt() {
		return this.harvestedAt;
	}

	public void setHarvestedAt(Instant harvestedAt) {
		this.harvestedAt = harvestedAt;
	}

}
