package dev.supreme.shelfmark.source;

import java.util.Collection;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** The enabled connectors, in the order results are merged and shown. */
public final class SourceRegistry {

	private final Map<SourceId, SourceConnector> connectors = new EnumMap<>(SourceId.class);

	public SourceRegistry(List<SourceConnector> connectors) {
		for (SourceConnector connector : connectors) {
			this.connectors.put(connector.id(), connector);
		}
	}

	public Optional<SourceConnector> find(SourceId id) {
		return Optional.ofNullable(this.connectors.get(id));
	}

	public Collection<SourceConnector> all() {
		return this.connectors.values();
	}

	public boolean isEnabled(SourceId id) {
		return this.connectors.containsKey(id);
	}

}
