package dev.supreme.shelfmark.api;

import java.time.LocalDate;
import java.time.LocalDateTime;

import org.springframework.batch.core.job.JobExecution;
import org.springframework.batch.core.job.parameters.JobParameters;
import org.springframework.batch.core.step.StepExecution;

/**
 * @param status Spring Batch status: STARTING, STARTED, COMPLETED, FAILED, STOPPED, ...
 * @param read records read from the repository
 * @param written records upserted or deleted in the local index
 * @param filtered records skipped because they had no title
 */
public record HarvestStatusResponse(long executionId, String status, String exitCode, String exitMessage,
		LocalDateTime createdAt, LocalDateTime startedAt, LocalDateTime endedAt, String set, LocalDate from,
		LocalDate until, Long maxRecords, long read, long written, long filtered) {

	static HarvestStatusResponse from(JobExecution execution) {
		JobParameters parameters = execution.getJobParameters();
		long read = 0;
		long written = 0;
		long filtered = 0;
		for (StepExecution step : execution.getStepExecutions()) {
			read += step.getReadCount();
			written += step.getWriteCount();
			filtered += step.getFilterCount();
		}
		String exitMessage = execution.getExitStatus().getExitDescription();
		if (exitMessage != null && exitMessage.length() > 500) {
			// Spring Batch stores stack traces here; the first lines are enough for an API client.
			exitMessage = exitMessage.substring(0, 500) + "\u2026";
		}
		return new HarvestStatusResponse(execution.getId(), execution.getStatus().name(),
				execution.getExitStatus().getExitCode(), exitMessage == null || exitMessage.isBlank() ? null : exitMessage,
				execution.getCreateTime(), execution.getStartTime(), execution.getEndTime(), parameters.getString("set"),
				parameters.getLocalDate("from"), parameters.getLocalDate("until"), parameters.getLong("maxRecords"), read,
				written, filtered);
	}

}
