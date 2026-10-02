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
public class StadiumDiagramService {

	private final StadiumRepository stadiumRepository;
	private final StoredFileService storedFileService;
	private final FileAccessService fileAccessService;
	private final CurrentUserProvider currentUserProvider;

	public StadiumDiagramService(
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
		Long previousFileId = stadium.getDiagramImageFileId();

		StoredFileDescriptor uploaded = storedFileService.upload(
				StoredFilePurpose.STADIUM_DIAGRAM,
				image);
		StoredFileDescriptor attached = storedFileService.attachOwnedTemporaryFiles(
				ownerId,
				StoredFilePurpose.STADIUM_DIAGRAM,
				List.of(uploaded.id()))
				.getFirst();
		stadium.changeDiagramImage(attached.id());
		Stadium saved = stadiumRepository.saveAndFlush(stadium);

		if (previousFileId != null) {
			storedFileService.retireAttachedFile(
					previousFileId,
					ownerId,
					StoredFilePurpose.STADIUM_DIAGRAM);
		}
		return StadiumResponse.from(saved);
	}

	@Transactional
	public void remove(Long stadiumId) {
		Long ownerId = currentUserProvider.requireUserId();
		Stadium stadium = requireOwned(stadiumId, ownerId);
		Long previousFileId = stadium.getDiagramImageFileId();
		if (previousFileId == null) {
			return;
		}
		stadium.changeDiagramImage(null);
		stadiumRepository.saveAndFlush(stadium);
		storedFileService.retireAttachedFile(
				previousFileId,
				ownerId,
				StoredFilePurpose.STADIUM_DIAGRAM);
	}

	@Transactional(readOnly = true)
	public AuthorizedStoredFileContent loadPublic(Long stadiumId) {
		Stadium stadium = stadiumRepository.findByIdAndStatus(stadiumId, StadiumStatus.ACTIVE)
				.filter(candidate -> candidate.getDiagramImageFileId() != null)
				.orElseThrow(() -> new ResourceNotFoundException("Stadium diagram not found"));
		return fileAccessService.loadPublicStadiumDiagram(stadium.getDiagramImageFileId());
	}

	private Stadium requireOwned(Long stadiumId, Long ownerId) {
		return stadiumRepository.findByIdAndOwnerId(stadiumId, ownerId)
				.orElseThrow(() -> new ResourceNotFoundException("Stadium not found"));
	}
}
