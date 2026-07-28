package com.footballbooking.file.api;

import org.springframework.core.io.InputStreamResource;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.footballbooking.file.application.AuthorizedStoredFileContent;
import com.footballbooking.file.application.FileAccessService;
import com.footballbooking.file.application.StoredFileService;
import com.footballbooking.file.domain.StoredFilePurpose;
import com.footballbooking.common.ratelimit.ActivityRateLimitAction;
import com.footballbooking.common.ratelimit.ActivityRateLimitService;

@RestController
@RequestMapping("/api/files")
public class FileController {

	private final StoredFileService storedFileService;
	private final FileAccessService fileAccessService;
	private final ActivityRateLimitService rateLimitService;

	public FileController(
			StoredFileService storedFileService,
			FileAccessService fileAccessService,
			ActivityRateLimitService rateLimitService) {
		this.storedFileService = storedFileService;
		this.fileAccessService = fileAccessService;
		this.rateLimitService = rateLimitService;
	}

	@PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
	@ResponseStatus(HttpStatus.CREATED)
	public StoredFileResponse upload(
			@RequestParam StoredFilePurpose purpose,
			@RequestPart("file") MultipartFile file) {
		if (purpose == StoredFilePurpose.POST_MEDIA) {
			rateLimitService.check(ActivityRateLimitAction.POST_UPLOAD);
		}
		else if (purpose == StoredFilePurpose.CHAT_ATTACHMENT) {
			rateLimitService.check(ActivityRateLimitAction.CHAT_UPLOAD);
		}
		return StoredFileResponse.from(storedFileService.upload(purpose, file));
	}

	@GetMapping("/{id}")
	public StoredFileResponse metadata(@PathVariable Long id) {
		return StoredFileResponse.from(fileAccessService.requireAccessibleMetadata(id));
	}

	@GetMapping("/{id}/content")
	public ResponseEntity<InputStreamResource> content(@PathVariable Long id) {
		AuthorizedStoredFileContent authorized = fileAccessService.loadAuthorized(id);
		MediaType mediaType = MediaType.parseMediaType(authorized.metadata().contentType());
		HttpHeaders headers = new HttpHeaders();
		ContentDisposition disposition = authorized.metadata().contentType().startsWith("image/")
				? ContentDisposition.inline()
						.filename(authorized.metadata().originalFileName())
						.build()
				: ContentDisposition.attachment()
						.filename(authorized.metadata().originalFileName())
						.build();
		headers.setContentDisposition(disposition);
		headers.setCacheControl(CacheControl.noStore());
		headers.set("X-Content-Type-Options", "nosniff");
		headers.setETag('"' + authorized.metadata().checksumSha256() + '"');
		return ResponseEntity.ok()
				.headers(headers)
				.contentType(mediaType)
				.contentLength(authorized.content().size())
				.body(new InputStreamResource(authorized.content().inputStream()));
	}

	@DeleteMapping("/{id}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public void deleteTemporary(@PathVariable Long id) {
		storedFileService.deleteTemporary(id);
	}
}
