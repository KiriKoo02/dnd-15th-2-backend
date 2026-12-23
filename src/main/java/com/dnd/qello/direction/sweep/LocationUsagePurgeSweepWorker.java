package com.dnd.qello.direction.sweep;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.dnd.qello.direction.repository.LocationUsageRecordRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Service
@RequiredArgsConstructor
@Slf4j
@Transactional(readOnly = true)
public class LocationUsagePurgeSweepWorker {

	private static final Duration RETENTION = Duration.ofDays(186);

	private final LocationUsageRecordRepository repository;
	private final Clock clock;

	// 회차에는 트랜잭션을 열지 않고 저장소의 배치 한 건씩 따로 커밋한다.
	@Transactional(propagation = Propagation.NOT_SUPPORTED)
	public BatchResult processBatch(BatchCommand command) {
		Instant cutoff = clock.instant().minus(RETENTION);
		int purged = 0;
		int batches = 0;
		try {
			while (batches < command.maxBatches()) {
				int count = repository.deleteExpired(cutoff, command.limit());
				purged += count;
				batches++;
				if (count < command.limit()) {
					return new BatchResult(purged, batches, false, null);
				}
			}
			return new BatchResult(purged, batches, true, null);
		} catch (DataAccessException failure) {
			String failureType = failure.getClass().getSimpleName();
			log.warn("위치정보 이용·제공사실 파기 중단: purged={} batches={} failureType={}",
					purged, batches, failureType);
			return new BatchResult(purged, batches, false, failureType);
		}
	}

	public record BatchCommand(int limit, int maxBatches) {
		public BatchCommand {
			if (limit < 1 || limit > 500 || maxBatches < 1 || maxBatches > 10) {
				throw new IllegalArgumentException("파기 배치는 1~500행, 회차당 1~10배치여야 합니다");
			}
		}
	}

	public record BatchResult(int purged, int batches, boolean capped, String failureType) {
		public boolean failed() {
			return failureType != null;
		}
	}
}
