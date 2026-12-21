package dev.supreme.shelfmark.harvest;

import java.time.Duration;

/** Seam for the politeness delay, so tests can record pauses instead of waiting. */
@FunctionalInterface
public interface Sleeper {

	Sleeper THREAD = duration -> Thread.sleep(duration);

	void sleep(Duration duration) throws InterruptedException;

}
