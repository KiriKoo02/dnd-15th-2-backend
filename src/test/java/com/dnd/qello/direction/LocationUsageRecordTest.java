/**
 * Created at: 2026-12-23T14:07:54Z
 * Source scenario: TEST-PLAN-GH-435-LOCATION-USAGE-RECORD-UNIT-001
 */
package com.dnd.qello.direction;

import java.time.Instant;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import com.dnd.qello.direction.domain.LocationUsageRecord;
import com.dnd.qello.direction.domain.LocationUsageRecord.Operation;

import static org.assertj.core.api.Assertions.assertThat;

class LocationUsageRecordTest {

	@ParameterizedTest
	@CsvSource({"11, UPDATE", "22, PREVIEW", "33, SEND", "44, MATCH"})
	@DisplayName("네 처리의 대상과 구분을 기록하되 고정 취득경로·서비스와 NULL 제공받는 자를 사용한다")
	void recordsApprovedMetadata(long subject, Operation operation) {
		Instant at = Instant.parse("2026-12-23T14:15:00Z");
		var record = new LocationUsageRecord(subject, operation, at);

		assertThat(record.subjectUserId()).isEqualTo(subject);
		assertThat(record.operation()).isEqualTo(operation);
		assertThat(record.usedAt()).isEqualTo(at);
		assertThat(record.acquisitionSource()).isEqualTo("DEVICE");
		assertThat(record.serviceName()).isEqualTo("Qello 방향 글 전달");
		assertThat(record.providedTo()).isNull();
	}
}
