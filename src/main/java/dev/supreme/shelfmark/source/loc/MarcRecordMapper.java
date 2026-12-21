package dev.supreme.shelfmark.source.loc;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.marc4j.marc.ControlField;
import org.marc4j.marc.DataField;
import org.marc4j.marc.Leader;
import org.marc4j.marc.Record;
import org.marc4j.marc.Subfield;
import org.marc4j.marc.VariableField;

import dev.supreme.shelfmark.source.BibRecord;
import dev.supreme.shelfmark.source.SourceId;
import dev.supreme.shelfmark.source.Text;

/**
 * Maps a MARC 21 bibliographic record to a {@link BibRecord}. Only the fields the search UI
 * shows are read; everything else in the record is ignored.
 */
public final class MarcRecordMapper {

	private static final Pattern YEAR = Pattern.compile("(1[5-9]\\d\\d|20\\d\\d)");

	private static final String[] AUTHOR_TAGS = { "100", "110", "111", "700", "710", "711" };

	private static final String[] SUBJECT_TAGS = { "600", "610", "611", "630", "650", "651" };

	public BibRecord map(Record record) {
		String lccn = lccn(record);
		String id = lccn != null ? lccn : Text.clean(record.getControlNumber());
		return new BibRecord(SourceId.LOC, id, title(record), authors(record), publisher(record), year(record),
				isbns(record), subjects(record), callNumber(record), format(record.getLeader()), summary(record),
				lccn != null ? "https://lccn.loc.gov/" + lccn : null);
	}

	/** LCCN from 010 $a, with the fixed-width padding removed ("   00269187 " to "00269187"). */
	static String lccn(Record record) {
		DataField field = dataField(record, "010");
		if (field == null || field.getSubfield('a') == null) {
			return null;
		}
		String value = field.getSubfield('a').getData().replaceAll("\\s+", "");
		return value.isEmpty() ? null : value;
	}

	static String title(Record record) {
		DataField field = dataField(record, "245");
		if (field == null) {
			return null;
		}
		String main = joinSubfields(field, "anp");
		String remainder = joinSubfields(field, "b");
		if (main == null) {
			return remainder;
		}
		return remainder == null ? main : main + ": " + remainder;
	}

	static List<String> authors(Record record) {
		List<String> names = new ArrayList<>();
		for (VariableField variable : record.getVariableFields(AUTHOR_TAGS)) {
			DataField field = (DataField) variable;
			String name = joinSubfields(field, field.getTag().endsWith("00") ? "aq" : "ab");
			if (name != null) {
				names.add(name);
			}
		}
		return Text.distinct(names, 10);
	}

	static String publisher(Record record) {
		// RDA records put the publisher in 264 with second indicator 1; older ones use 260.
		for (VariableField variable : record.getVariableFields("264")) {
			DataField field = (DataField) variable;
			if (field.getIndicator2() == '1' && field.getSubfield('b') != null) {
				return Text.trimIsbd(field.getSubfield('b').getData());
			}
		}
		DataField legacy = dataField(record, "260");
		if (legacy != null && legacy.getSubfield('b') != null) {
			return Text.trimIsbd(legacy.getSubfield('b').getData());
		}
		return null;
	}

	static Integer year(Record record) {
		VariableField fixed = record.getVariableField("008");
		if (fixed instanceof ControlField control && control.getData().length() >= 11) {
			String date1 = control.getData().substring(7, 11);
			if (date1.matches("\\d{4}") && !date1.equals("0000")) {
				return Integer.valueOf(date1);
			}
		}
		for (String tag : new String[] { "264", "260" }) {
			DataField field = dataField(record, tag);
			if (field != null && field.getSubfield('c') != null) {
				Matcher matcher = YEAR.matcher(field.getSubfield('c').getData());
				if (matcher.find()) {
					return Integer.valueOf(matcher.group(1));
				}
			}
		}
		return null;
	}

	static List<String> isbns(Record record) {
		List<String> isbns = new ArrayList<>();
		for (VariableField variable : record.getVariableFields("020")) {
			Subfield subfield = ((DataField) variable).getSubfield('a');
			if (subfield != null) {
				// Keep the number, drop qualifiers such as "(pbk.)" or ": $45.00".
				String number = subfield.getData().trim().split("[\\s(:]", 2)[0];
				if (!number.isEmpty()) {
					isbns.add(number);
				}
			}
		}
		return Text.distinct(isbns, 20);
	}

	static List<String> subjects(Record record) {
		List<String> headings = new ArrayList<>();
		for (VariableField variable : record.getVariableFields(SUBJECT_TAGS)) {
			DataField field = (DataField) variable;
			List<String> parts = new ArrayList<>();
			for (Subfield subfield : field.getSubfields()) {
				if ("abcdqtvxyz".indexOf(subfield.getCode()) >= 0) {
					String part = Text.trimIsbd(subfield.getData());
					if (part != null) {
						parts.add(part);
					}
				}
			}
			if (!parts.isEmpty()) {
				headings.add(String.join(" -- ", parts));
			}
		}
		return Text.distinct(headings, 15);
	}

	static String callNumber(Record record) {
		for (String tag : new String[] { "050", "090" }) {
			DataField field = dataField(record, tag);
			if (field != null && field.getSubfield('a') != null) {
				String classPart = Text.clean(field.getSubfield('a').getData());
				Subfield item = field.getSubfield('b');
				String itemPart = item == null ? null : Text.clean(item.getData());
				return itemPart == null ? classPart : classPart + " " + itemPart;
			}
		}
		return null;
	}

	static String summary(Record record) {
		DataField field = dataField(record, "520");
		return field == null || field.getSubfield('a') == null ? null
				: Text.truncate(Text.clean(field.getSubfield('a').getData()), 2000);
	}

	/** Leader/06 (type of record) and /07 (bibliographic level), reduced to a short label. */
	static String format(Leader leader) {
		if (leader == null) {
			return null;
		}
		char type = leader.getTypeOfRecord();
		char level = leader.getImplDefined1().length > 0 ? leader.getImplDefined1()[0] : ' ';
		if ((type == 'a' || type == 't') && level == 's') {
			return "Serial";
		}
		return switch (type) {
			case 'a', 't' -> "Book";
			case 'c', 'd' -> "Music score";
			case 'e', 'f' -> "Map";
			case 'g', 'k', 'r' -> "Visual material";
			case 'i' -> "Audio";
			case 'j' -> "Music recording";
			case 'm' -> "Computer file";
			case 'p' -> "Mixed materials";
			default -> null;
		};
	}

	private static DataField dataField(Record record, String tag) {
		VariableField field = record.getVariableField(tag);
		return field instanceof DataField data ? data : null;
	}

	private static String joinSubfields(DataField field, String codes) {
		List<String> parts = new ArrayList<>();
		for (Subfield subfield : field.getSubfields()) {
			if (codes.indexOf(subfield.getCode()) >= 0) {
				String part = Text.trimIsbd(subfield.getData());
				if (part != null) {
					parts.add(part);
				}
			}
		}
		return parts.isEmpty() ? null : String.join(" ", parts);
	}

}
