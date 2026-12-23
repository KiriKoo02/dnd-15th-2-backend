package com.dnd.qello.direction.domain;

import java.time.Instant;

public record LocationUsageRecord(long subjectUserId, Operation operation, Instant usedAt) {

	public String acquisitionSource() {
		return "DEVICE";
	}

	public String serviceName() {
		return "Qello 방향 글 전달";
	}

	public String providedTo() {
		return null;
	}

	public enum Operation {
		UPDATE, PREVIEW, SEND, MATCH
	}
}
