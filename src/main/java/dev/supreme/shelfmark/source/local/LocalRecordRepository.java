package dev.supreme.shelfmark.source.local;

import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface LocalRecordRepository extends JpaRepository<LocalRecord, Long> {

	List<LocalRecord> findAllByOaiIdentifierIn(Collection<String> oaiIdentifiers);

	long deleteByOaiIdentifierIn(Collection<String> oaiIdentifiers);

}
