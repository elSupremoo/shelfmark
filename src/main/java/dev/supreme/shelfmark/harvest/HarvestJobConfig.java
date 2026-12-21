package dev.supreme.shelfmark.harvest;

import java.time.Clock;
import java.time.LocalDate;

import org.springframework.batch.core.configuration.annotation.StepScope;
import org.springframework.batch.core.job.Job;
import org.springframework.batch.core.job.builder.JobBuilder;
import org.springframework.batch.core.repository.JobRepository;
import org.springframework.batch.core.step.Step;
import org.springframework.batch.core.step.builder.StepBuilder;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.batch.autoconfigure.BatchTaskExecutor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.task.SimpleAsyncTaskExecutor;
import org.springframework.core.task.TaskExecutor;
import org.springframework.transaction.PlatformTransactionManager;

import dev.supreme.shelfmark.config.HttpClientFactory;
import dev.supreme.shelfmark.config.ShelfmarkProperties;
import dev.supreme.shelfmark.source.local.LocalRecordRepository;

@Configuration(proxyBeanMethods = false)
public class HarvestJobConfig {

	public static final String JOB_NAME = "oaiHarvest";

	public static final String STEP_NAME = "harvestRecords";

	@Bean
	OaiPmhClient oaiPmhClient(HttpClientFactory clients, ShelfmarkProperties properties) {
		ShelfmarkProperties.Harvest harvest = properties.harvest();
		return new OaiPmhClient(clients.create("OAI-PMH", harvest.baseUrl(), harvest.timeout()));
	}

	@Bean
	Sleeper harvestSleeper() {
		return Sleeper.THREAD;
	}

	/** Runs jobs off the request thread, so POST /api/admin/harvest returns at once. */
	@Bean
	@BatchTaskExecutor
	TaskExecutor batchTaskExecutor() {
		SimpleAsyncTaskExecutor executor = new SimpleAsyncTaskExecutor("harvest-");
		executor.setVirtualThreads(true);
		return executor;
	}

	@Bean
	@StepScope
	OaiPmhItemReader oaiPmhItemReader(OaiPmhClient client, ShelfmarkProperties properties, Sleeper sleeper,
			@Value("#{jobParameters['set']}") String set, @Value("#{jobParameters['from']}") LocalDate from,
			@Value("#{jobParameters['until']}") LocalDate until,
			@Value("#{jobParameters['maxRecords']}") Long maxRecords) {
		ShelfmarkProperties.Harvest harvest = properties.harvest();
		HarvestRequestParameters parameters = new HarvestRequestParameters(harvest.metadataPrefix(),
				set == null || set.isBlank() ? null : set, from, until);
		int cap = maxRecords == null ? harvest.maxRecords() : Math.toIntExact(maxRecords);
		return new OaiPmhItemReader(client, parameters, cap, harvest.delay(), sleeper);
	}

	@Bean
	LocalRecordWriter localRecordWriter(LocalRecordRepository repository) {
		return new LocalRecordWriter(repository, Clock.systemUTC());
	}

	@Bean
	Step harvestStep(JobRepository jobRepository, PlatformTransactionManager transactionManager,
			OaiPmhItemReader reader, LocalRecordWriter writer, ShelfmarkProperties properties) {
		return new StepBuilder(STEP_NAME, jobRepository)
			.<OaiRecord, HarvestedRecord>chunk(properties.harvest().chunkSize())
			.reader(reader)
			.processor(new DublinCoreProcessor())
			.writer(writer)
			.transactionManager(transactionManager)
			.build();
	}

	@Bean
	Job harvestJob(JobRepository jobRepository, Step harvestStep) {
		return new JobBuilder(JOB_NAME, jobRepository).start(harvestStep).build();
	}

}
