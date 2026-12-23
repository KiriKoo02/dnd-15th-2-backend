package com.dnd.qello.scheduling.config;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

import com.dnd.qello.direction.sweep.LocationUsagePurgeSweepWorker.BatchCommand;

@ConfigurationProperties(prefix = "qello.worker.scheduling.location-usage-purge-sweep")
public record LocationUsagePurgeSweepProperties(boolean enabled, Duration fixedDelay, int batchSize,
		int maxBatchesPerRun) {

	public LocationUsagePurgeSweepProperties {
		if (enabled) {
			if (fixedDelay == null || fixedDelay.isZero() || fixedDelay.isNegative()) {
				throw new IllegalArgumentException("location-usage-purge-sweep.fixed-delay는 양수인 기간이어야 합니다");
			}
			new BatchCommand(batchSize, maxBatchesPerRun);
		}
	}
}
