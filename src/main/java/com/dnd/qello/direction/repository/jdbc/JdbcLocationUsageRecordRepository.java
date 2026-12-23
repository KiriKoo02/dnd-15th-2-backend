package com.dnd.qello.direction.repository.jdbc;

import java.sql.SQLException;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.Instant;

import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import com.dnd.qello.direction.domain.LocationUsageRecord;
import com.dnd.qello.direction.repository.LocationUsageRecordRepository;

import lombok.RequiredArgsConstructor;

@Repository
@RequiredArgsConstructor
public class JdbcLocationUsageRecordRepository implements LocationUsageRecordRepository {

	private static final String INSERT = """
			INSERT INTO location_usage_record
			    (subject_user_id, acquisition_source, service_name, operation_code, provided_to, used_at)
			VALUES (:subject, :source, :service, :operation, :providedTo, :usedAt)
			""";

	// 후보를 한 번만 계산해 한 문장에서 삭제하는 최대 행 수를 보장한다.
	private static final String DELETE_EXPIRED = """
			WITH candidate AS MATERIALIZED (
			    SELECT id
			    FROM location_usage_record
			    WHERE used_at < :cutoff
			    ORDER BY used_at, id
			    LIMIT :limit
			    FOR UPDATE SKIP LOCKED
			)
			DELETE FROM location_usage_record target
			USING candidate
			WHERE target.id = candidate.id
			  AND target.used_at < :cutoff
			""";

	private final NamedParameterJdbcTemplate jdbc;

	@Override
	public void append(LocationUsageRecord record) {
		MapSqlParameterSource parameters = new MapSqlParameterSource()
				.addValue("subject", record.subjectUserId())
				.addValue("source", record.acquisitionSource())
				.addValue("service", record.serviceName())
				.addValue("operation", record.operation().name())
				.addValue("providedTo", record.providedTo(), Types.VARCHAR)
				.addValue("usedAt", Timestamp.from(record.usedAt()));
		int inserted;
		try {
			inserted = jdbc.update(INSERT, parameters);
		} catch (DataAccessException failure) {
			// DB 메시지에는 행 값이 들어갈 수 있다. 원인 원문을 남기거나 발송의 멱등 경쟁으로 분류하지 않는다.
			throw new AppendFailure(failureDiagnostic(failure));
		}
		if (inserted != 1) {
			throw new AppendFailure(null);
		}
	}

	private static String failureDiagnostic(DataAccessException failure) {
		for (Throwable cause = failure; cause != null; cause = cause.getCause()) {
			if (cause instanceof SQLException sqlFailure) {
				String state = sqlFailure.getSQLState();
				if (state != null && state.matches("[0-9A-Z]{5}")) {
					return state;
				}
			}
		}
		return failure.getClass().getSimpleName();
	}

	@Override
	@Transactional
	public int deleteExpired(Instant cutoff, int limit) {
		return jdbc.update(DELETE_EXPIRED, new MapSqlParameterSource()
				.addValue("cutoff", Timestamp.from(cutoff))
				.addValue("limit", limit));
	}

	private static final class AppendFailure extends DataAccessException {
		private AppendFailure(String diagnostic) {
			super("위치정보 이용·제공사실을 저장하지 못했습니다" + (diagnostic == null ? "" : " (" + diagnostic + ")"));
		}
	}
}
