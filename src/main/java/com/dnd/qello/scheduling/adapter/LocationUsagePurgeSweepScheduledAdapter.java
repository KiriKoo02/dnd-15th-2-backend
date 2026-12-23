package com.dnd.qello.scheduling.adapter;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.dnd.qello.direction.sweep.LocationUsagePurgeSweepWorker;
import com.dnd.qello.direction.sweep.LocationUsagePurgeSweepWorker.BatchCommand;
import com.dnd.qello.direction.sweep.LocationUsagePurgeSweepWorker.BatchResult;
import com.dnd.qello.scheduling.config.LocationUsagePurgeSweepProperties;
import com.dnd.qello.scheduling.observability.WorkerMetrics;
import com.dnd.qello.scheduling.observability.WorkerMetrics.Outcome;
import com.dnd.qello.scheduling.observability.WorkerMetrics.WorkerName;

import lombok.RequiredArgsConstructor;

@Component
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "qello.worker.scheduling", name = {"enabled",
		"location-usage-purge-sweep.enabled"}, havingValue = "true")
public class LocationUsagePurgeSweepScheduledAdapter {

	private final LocationUsagePurgeSweepWorker worker;
	private final LocationUsagePurgeSweepProperties properties;
	private final WorkerMetrics metrics;

	@Scheduled(fixedDelayString = "${qello.worker.scheduling.location-usage-purge-sweep.fixed-delay}")
	void runOnce() {
		WorkerName name = WorkerName.LOCATION_USAGE_PURGE_SWEEP;
		try {
			BatchResult result = worker
					.processBatch(new BatchCommand(properties.batchSize(), properties.maxBatchesPerRun()));
			metrics.recordOutcome(name, Outcome.PURGED, result.purged());
			metrics.recordOutcome(name, Outcome.CAPPED, result.capped() ? 1 : 0);
			metrics.recordOutcome(name, Outcome.FAILED, result.failed() ? 1 : 0);
		} catch (RuntimeException failure) {
			metrics.recordOutcome(name, Outcome.BATCH_FAILED, 1);
			throw failure;
		}
	}
}
