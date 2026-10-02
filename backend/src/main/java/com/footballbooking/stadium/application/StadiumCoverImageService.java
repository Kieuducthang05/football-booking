package com.footballbooking.stadium.application;

import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import com.footballbooking.common.exception.ResourceNotFoundException;
import com.footballbooking.config.security.CurrentUserProvider;
import com.footballbooking.file.application.AuthorizedStoredFileContent;
import com.footballbooking.file.application.FileAccessService;
import com.footballbooking.file.application.StoredFileDescriptor;
import com.footballbooking.file.application.StoredFileService;
import com.footballbooking.file.domain.StoredFilePurpose;
import com.footballbooking.stadium.api.StadiumResponse;
import com.footballbooking.stadium.domain.Stadium;
import com.footballbooking.stadium.domain.StadiumStatus;
import com.footballbooking.stadium.infrastructure.StadiumRepository;

@Service
public class StadiumCoverImageService {

	private final StadiumRepository stadiumRepository;
	private final StoredFileService storedFileService;
	private final FileAccessService fileAccessService;
	private final CurrentUserProvider currentUserProvider;

	public StadiumCoverImageService(
			StadiumRepository stadiumRepository,
			StoredFileService storedFileService,
			FileAccessService fileAccessService,
			CurrentUserProvider currentUserProvider) {
		this.stadiumRepository = stadiumRepository;
		this.storedFileService = storedFileService;
		this.fileAccessService = fileAccessService;
		this.currentUserProvider = currentUserProvider;
	}

	@Transactional
	public StadiumResponse replace(Long stadiumId, MultipartFile image) {
		Long ownerId = currentUserProvider.requireUserId();
		Stadium stadium = requireOwned(stadiumId, ownerId);
		Long previousFileId = stadium.getCoverImageFileId();

		StoredFileDescriptor uploaded = storedFileService.upload(
				StoredFilePurpose.STADIUM_COVER_IMAGE,
				image);
		StoredFileDescriptor attached = storedFileService.attachOwnedTemporaryFiles(
				ownerId,
				StoredFilePurpose.STADIUM_COVER_IMAGE,
				List.of(uploaded.id()))
				.getFirst();
		stadium.changeCoverImage(attached.id());
		Stadium saved = stadiumRepository.saveAndFlush(stadium);

		if (previousFileId != null) {
			storedFileService.retireAttachedFile(
					previousFileId,
					ownerId,
					StoredFilePurpose.STADIUM_COVER_IMAGE);
		}
		return StadiumResponse.from(saved);
	}

	@Transactional
	public void remove(Long stadiumId) {
		Long ownerId = currentUserProvider.requireUserId();
		Stadium stadium = requireOwned(stadiumId, ownerId);
		Long previousFileId = stadium.getCoverImageFileId();
		if (previousFileId == null) {
			return;
		}
		stadium.changeCoverImage(null);
		stadiumRepository.saveAndFlush(stadium);
		storedFileService.retireAttachedFile(
				previousFileId,
				ownerId,
				StoredFilePurpose.STADIUM_COVER_IMAGE);
	}

	@Transactional(readOnly = true)
	public AuthorizedStoredFileContent loadPublic(Long stadiumId) {
		Stadium stadium = stadiumRepository.findByIdAndStatus(stadiumId, StadiumStatus.ACTIVE)
				.filter(candidate -> candidate.getCoverImageFileId() != null)
				.orElseThrow(() -> new ResourceNotFoundException("Stadium cover image not found"));
		return fileAccessService.loadPublicStadiumCover(stadium.getCoverImageFileId());
	}

	private Stadium requireOwned(Long stadiumId, Long ownerId) {
		return stadiumRepository.findByIdAndOwnerId(stadiumId, ownerId)
				.orElseThrow(() -> new ResourceNotFoundException("Stadium not found"));
	}
}
