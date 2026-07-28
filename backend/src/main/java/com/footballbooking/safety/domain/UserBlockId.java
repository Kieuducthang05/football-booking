package com.footballbooking.safety.domain;

import java.io.Serializable;
import java.util.Objects;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

@Embeddable
public class UserBlockId implements Serializable {

	@Column(name = "blocker_id")
	private Long blockerId;

	@Column(name = "blocked_id")
	private Long blockedId;

	protected UserBlockId() {
	}

	public UserBlockId(Long blockerId, Long blockedId) {
		this.blockerId = blockerId;
		this.blockedId = blockedId;
	}

	public Long getBlockerId() {
		return blockerId;
	}

	public Long getBlockedId() {
		return blockedId;
	}

	@Override
	public boolean equals(Object value) {
		if (this == value) {
			return true;
		}
		if (!(value instanceof UserBlockId other)) {
			return false;
		}
		return Objects.equals(blockerId, other.blockerId)
				&& Objects.equals(blockedId, other.blockedId);
	}

	@Override
	public int hashCode() {
		return Objects.hash(blockerId, blockedId);
	}
}
