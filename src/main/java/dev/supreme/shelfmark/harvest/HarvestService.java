package dev.supreme.shelfmark.harvest;

import java.time.LocalDate;
import java.util.concurrent.locks.ReentrantLock;

import org.springframework.batch.core.job.Job;
import org.springframework.batch.core.job.JobExecution;
import org.springframework.batch.core.job.parameters.JobParameters;
import org.springframework.batch.core.job.parameters.JobParametersBuilder;
import org.springframework.batch.core.launch.JobOperator;
import org.springframework.batch.core.repository.JobRepository;

/**
 * Starts harvest runs and reports on them. Only one run may be active at a time: two runs
 * writing the same identifiers would race on the unique key, and one polite harvester per
 * repository is the point.
 */
public class HarvestService {

	private final JobOperator jobOperator;

	private final JobRepository jobRepository;

	private final Job job;

	private final ReentrantLock startLock = new ReentrantLock();

	public HarvestService(JobOperator jobOperator, JobRepository jobRepository, Job job) {
		this.jobOperator = jobOperator;
		this.jobRepository = jobRepository;
		this.job = job;
	}

	public JobExecution start(String set, LocalDate from, LocalDate until, int maxRecords) {
		JobParametersBuilder parameters = new JobParametersBuilder()
			// A fresh identifying value per request: every POST is a new run, and re-running the
			// same selection is safe because the writer upserts.
			.addLong("requestedAt", System.currentTimeMillis())
			.addLong("maxRecords", (long) maxRecords, false);
		if (set != null && !set.isBlank()) {
			parameters.addString("set", set, false);
		}
		if (from != null) {
			parameters.addLocalDate("from", from, false);
		}
		if (until != null) {
			parameters.addLocalDate("until", until, false);
		}
		JobParameters jobParameters = parameters.toJobParameters();
		this.startLock.lock();
		try {
			if (!this.jobRepository.findRunningJobExecutions(HarvestJobConfig.JOB_NAME).isEmpty()) {
				throw new HarvestAlreadyRunningException();
			}
			return this.jobOperator.start(this.job, jobParameters);
		}
		catch (HarvestAlreadyRunningException ex) {
			throw ex;
		}
		catch (Exception ex) {
			throw new IllegalStateException("Could not start harvest job", ex);
		}
		finally {
			this.startLock.unlock();
		}
	}

	/** Returns the execution, or null when the id is unknown or belongs to another job. */
	public JobExecution find(long executionId) {
		JobExecution execution = this.jobRepository.getJobExecution(executionId);
		if (execution == null || !HarvestJobConfig.JOB_NAME.equals(execution.getJobInstance().getJobName())) {
			return null;
		}
		return execution;
	}

	public static class HarvestAlreadyRunningException extends RuntimeException {

		public HarvestAlreadyRunningException() {
			super("A harvest is already running");
		}

	}

}
