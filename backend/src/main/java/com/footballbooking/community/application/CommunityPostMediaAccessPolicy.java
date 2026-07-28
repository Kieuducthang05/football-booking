package com.footballbooking.community.application;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.footballbooking.community.infrastructure.CommunityPostMediaRepository;
import com.footballbooking.file.application.StoredFileAccessPolicy;
import com.footballbooking.file.application.StoredFileDescriptor;
import com.footballbooking.file.domain.StoredFilePurpose;

@Component
public class CommunityPostMediaAccessPolicy implements StoredFileAccessPolicy {

	private final CommunityPostMediaRepository mediaRepository;

	public CommunityPostMediaAccessPolicy(CommunityPostMediaRepository mediaRepository) {
		this.mediaRepository = mediaRepository;
	}

	@Override
	public boolean supports(StoredFilePurpose purpose) {
		return purpose == StoredFilePurpose.POST_MEDIA;
	}

	@Override
	@Transactional(readOnly = true)
	public boolean canAccess(Long userId, StoredFileDescriptor file) {
		return mediaRepository.existsAccessibleMedia(file.id(), userId);
	}
}
