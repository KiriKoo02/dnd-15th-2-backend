/**
 * Created at: 2026-12-23T14:07:54Z
 * Source scenario: TEST-PLAN-GH-435-LOCATION-USAGE-RECORD-UNIT-002
 */
package com.dnd.qello.direction;

import java.time.Clock;
import java.time.Instant;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.dao.DataIntegrityViolationException;

import com.dnd.qello.direction.repository.LocationUsageRecordRepository;
import com.dnd.qello.direction.sweep.LocationUsagePurgeSweepWorker;
import com.dnd.qello.direction.sweep.LocationUsagePurgeSweepWorker.BatchCommand;
import com.dnd.qello.direction.sweep.LocationUsagePurgeSweepWorker.BatchResult;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class LocationUsagePurgeSweepWorkerTest {

	private final LocationUsageRecordRepository repository = mock(LocationUsageRecordRepository.class);
	private final Clock clock = mock(Clock.class);
	private final LocationUsagePurgeSweepWorker worker = new LocationUsagePurgeSweepWorker(repository, clock);

	@ParameterizedTest
	@CsvSource({"2024-02-29T12:00:00Z, 2023-08-27T12:00:00Z",
			"2026-08-31T23:59:00Z, 2026-02-26T23:59:00Z"})
	@DisplayName("월말과 윤일에도 처음 읽은 UTC 시각에서 186일을 뺀 경계로 모든 배치를 처리한다")
	void reusesOneCutoffUntilLimit(Instant now, Instant cutoff) {
		when(clock.instant()).thenReturn(now, now.plusSeconds(60));
		when(repository.deleteExpired(cutoff, 2)).thenReturn(2);

		assertThat(worker.processBatch(new BatchCommand(2, 10))).isEqualTo(new BatchResult(20, 10, true, null));
		verify(clock).instant();
		verify(repository, times(10)).deleteExpired(cutoff, 2);
	}

	@Test
	@DisplayName("두 번째 배치가 실패해도 이전 배치의 성공 수를 반환하고 이후 배치를 실행하지 않는다")
	void stopsAfterFailedBatch() {
		when(clock.instant()).thenReturn(Instant.parse("2024-02-29T12:00:00Z"));
		Instant cutoff = Instant.parse("2023-08-27T12:00:00Z");
		when(repository.deleteExpired(cutoff, 2)).thenReturn(2)
				.thenThrow(new DataIntegrityViolationException("synthetic fixture"));

		assertThat(worker.processBatch(new BatchCommand(2, 10)))
				.isEqualTo(new BatchResult(2, 1, false, "DataIntegrityViolationException"));
		verify(repository, times(2)).deleteExpired(cutoff, 2);
	}

	@ParameterizedTest
	@CsvSource({"0, 1", "501, 1", "1, 0", "1, 11"})
	@DisplayName("파기 명령은 운영 상한과 양수 조건을 지킨다")
	void rejectsOutOfRangeBatch(int limit, int maxBatches) {
		assertThatIllegalArgumentException().isThrownBy(() -> new BatchCommand(limit, maxBatches));
	}
}
