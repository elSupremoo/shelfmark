package dev.supreme.shelfmark.config;

import org.springframework.batch.core.job.Job;
import org.springframework.batch.core.launch.JobOperator;
import org.springframework.batch.core.repository.JobRepository;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import dev.supreme.shelfmark.harvest.HarvestService;

@Configuration(proxyBeanMethods = false)
public class HarvestConfig {

	@Bean
	HarvestService harvestService(JobOperator jobOperator, JobRepository jobRepository, Job harvestJob) {
		return new HarvestService(jobOperator, jobRepository, harvestJob);
	}

}
