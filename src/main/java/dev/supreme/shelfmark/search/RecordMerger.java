package dev.supreme.shelfmark.search;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;

import dev.supreme.shelfmark.source.BibRecord;
import dev.supreme.shelfmark.source.Isbn;
import dev.supreme.shelfmark.source.SourceId;
import dev.supreme.shelfmark.source.Text;

/**
 * Merges results from several sources into one list.
 *
 * <p>Two records are treated as the same item when they share a valid ISBN (compared in
 * ISBN-13 form), or failing that when their normalized title and first author's surname
 * match. Records without an author never match on title alone: too many unrelated items
 * share titles like "Annual report". Matching is transitive, so a catalog record with an
 * ISBN can pull together an Open Library work and a repository record without one.
 *
 * <p>Within a group, sources are trusted in the order Library of Congress, local repository,
 * Open Library: the catalog record has authority-controlled headings and a call number, and
 * Open Library aggregates user-edited data. Results are ordered by the best position any
 * member held in its own source's ranking, so each source's top hits stay near the top.
 */
public class RecordMerger {

	private static final List<SourceId> PRIORITY = List.of(SourceId.LOC, SourceId.LOCAL, SourceId.OPEN_LIBRARY);

	private static final int MAX_SUBJECTS = 15;

	private static final int MAX_ISBNS = 12;

	public List<MergedRecord> merge(List<List<BibRecord>> resultsPerSource) {
		List<Entry> entries = new ArrayList<>();
		for (List<BibRecord> results : resultsPerSource) {
			for (int rank = 0; rank < results.size(); rank++) {
				entries.add(new Entry(results.get(rank), rank));
			}
		}
		UnionFind groups = new UnionFind(entries.size());
		Map<String, Integer> firstByIsbn = new HashMap<>();
		for (int i = 0; i < entries.size(); i++) {
			for (String isbn : isbn13s(entries.get(i).record())) {
				Integer previous = firstByIsbn.putIfAbsent(isbn, i);
				if (previous != null) {
					groups.union(previous, i);
				}
			}
		}
		Map<String, Integer> firstByKey = new HashMap<>();
		for (int i = 0; i < entries.size(); i++) {
			int index = i;
			matchKey(entries.get(i).record()).ifPresent(key -> {
				Integer previous = firstByKey.putIfAbsent(key, index);
				if (previous != null) {
					groups.union(previous, index);
				}
			});
		}

		Map<Integer, List<Entry>> byRoot = new LinkedHashMap<>();
		for (int i = 0; i < entries.size(); i++) {
			byRoot.computeIfAbsent(groups.find(i), k -> new ArrayList<>()).add(entries.get(i));
		}
		return byRoot.values()
			.stream()
			.sorted(Comparator.comparingInt(RecordMerger::bestRank)
				.thenComparingInt(group -> priorityOf(primary(group).record().source())))
			.map(RecordMerger::combine)
			.toList();
	}

	static Set<String> isbn13s(BibRecord record) {
		Set<String> isbns = new LinkedHashSet<>();
		for (String raw : record.isbns()) {
			Isbn.toIsbn13(raw).ifPresent(isbns::add);
		}
		return isbns;
	}

	/** Normalized "title|surname" key, or empty when the record lacks a title or an author. */
	static Optional<String> matchKey(BibRecord record) {
		String title = normalizeTitle(record.title());
		String surname = record.authors().isEmpty() ? "" : surname(record.authors().get(0));
		if (title.isEmpty() || surname.isEmpty()) {
			return Optional.empty();
		}
		return Optional.of(title + "|" + surname);
	}

	static String normalizeTitle(String title) {
		String folded = Text.fold(title);
		int colon = folded.indexOf(':');
		if (colon > 0) {
			folded = folded.substring(0, colon);
		}
		folded = folded.replaceAll("[^\\p{Alnum}]+", " ").trim();
		return folded.replaceFirst("^(the|a|an) ", "");
	}

	/** "Healy, Kieran, 1973-" and "Kieran Healy" both give "healy". */
	static String surname(String name) {
		String folded = Text.fold(name).trim();
		String candidate;
		int comma = folded.indexOf(',');
		if (comma > 0) {
			candidate = folded.substring(0, comma);
		}
		else {
			String[] parts = folded.replaceAll("\\b(jr|sr|ii|iii|phd)\\.?$", "").trim().split("\\s+");
			candidate = parts[parts.length - 1];
		}
		return candidate.replaceAll("[^\\p{Alnum}]", "");
	}

	private static MergedRecord combine(List<Entry> group) {
		List<BibRecord> members = group.stream()
			.map(Entry::record)
			.sorted(Comparator.comparingInt((BibRecord r) -> priorityOf(r.source())))
			.toList();
		Set<String> isbns = new LinkedHashSet<>();
		List<String> subjects = new ArrayList<>();
		List<MergedRecord.Holding> holdings = new ArrayList<>();
		for (BibRecord member : members) {
			isbns.addAll(isbn13s(member));
			subjects.addAll(member.subjects());
			holdings.add(new MergedRecord.Holding(member.source(), member.sourceId(), member.url()));
		}
		return new MergedRecord(first(members, BibRecord::title), firstNonEmpty(members), first(members, BibRecord::publisher),
				first(members, BibRecord::year), isbns.stream().limit(MAX_ISBNS).toList(),
				Text.distinct(subjects, MAX_SUBJECTS), first(members, BibRecord::callNumber),
				first(members, BibRecord::format), first(members, BibRecord::description), holdings);
	}

	private static <T> T first(List<BibRecord> members, Function<BibRecord, T> field) {
		for (BibRecord member : members) {
			T value = field.apply(member);
			if (value != null) {
				return value;
			}
		}
		return null;
	}

	private static List<String> firstNonEmpty(List<BibRecord> members) {
		return members.stream().map(BibRecord::authors).filter(a -> !a.isEmpty()).findFirst().orElse(List.of());
	}

	private static Entry primary(List<Entry> group) {
		return group.stream().min(Comparator.comparingInt(e -> priorityOf(e.record().source()))).orElseThrow();
	}

	private static int bestRank(List<Entry> group) {
		return group.stream().mapToInt(Entry::rank).min().orElse(Integer.MAX_VALUE);
	}

	private static int priorityOf(SourceId source) {
		int index = PRIORITY.indexOf(source);
		return index < 0 ? PRIORITY.size() : index;
	}

	private record Entry(BibRecord record, int rank) {
	}

	private static final class UnionFind {

		private final int[] parent;

		UnionFind(int size) {
			this.parent = new int[size];
			for (int i = 0; i < size; i++) {
				this.parent[i] = i;
			}
		}

		int find(int i) {
			while (this.parent[i] != i) {
				this.parent[i] = this.parent[this.parent[i]];
				i = this.parent[i];
			}
			return i;
		}

		void union(int a, int b) {
			int rootA = find(a);
			int rootB = find(b);
			if (rootA != rootB) {
				// Keep the earlier entry as root so group order is stable.
				this.parent[Math.max(rootA, rootB)] = Math.min(rootA, rootB);
			}
		}

	}

}
