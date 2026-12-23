package com.dnd.qello.direction.repository;

import java.time.Instant;

import com.dnd.qello.direction.domain.LocationUsageRecord;

public interface LocationUsageRecordRepository {

	void append(LocationUsageRecord record);

	int deleteExpired(Instant cutoff, int limit);
}
