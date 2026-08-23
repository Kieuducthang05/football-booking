package com.footballbooking.stadium.api;

public final class StadiumImageUrl {

	private StadiumImageUrl() {
	}

	public static String cover(Long stadiumId, Long fileId) {
		if (stadiumId == null || fileId == null) {
			return null;
		}
		return "/api/public/stadiums/" + stadiumId + "/cover-image?v=" + fileId;
	}

	public static String diagram(Long stadiumId, Long fileId) {
		if (stadiumId == null || fileId == null) {
			return null;
		}
		return "/api/public/stadiums/" + stadiumId + "/diagram?v=" + fileId;
	}
}
