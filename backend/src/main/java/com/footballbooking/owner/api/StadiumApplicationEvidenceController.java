package com.footballbooking.owner.api;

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
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.footballbooking.owner.application.StadiumApplicationEvidenceService;
import com.footballbooking.owner.domain.EvidenceCategory;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/stadium-application-files")
public class StadiumApplicationEvidenceController {

	private final StadiumApplicationEvidenceService evidenceService;

	public StadiumApplicationEvidenceController(StadiumApplicationEvidenceService evidenceService) {
		this.evidenceService = evidenceService;
	}

	@PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
	public UploadStadiumApplicationEvidenceResponse upload(
			@RequestPart("file") MultipartFile file,
			@RequestParam EvidenceCategory category,
			@RequestParam(required = false) String title) {
		return evidenceService.upload(file, category, title);
	}

	@PostMapping("/links")
	@ResponseStatus(HttpStatus.CREATED)
	public UploadStadiumApplicationEvidenceResponse addLink(
			@Valid @RequestBody CreateStadiumApplicationEvidenceLinkRequest request) {
		return evidenceService.addLink(request.category(), request.title(), request.externalUrl());
	}

	@DeleteMapping("/{id}")
	public ResponseEntity<Void> delete(@PathVariable Long id) {
		evidenceService.delete(id);
		return ResponseEntity.noContent().build();
	}

	@GetMapping("/{id}/content")
	public ResponseEntity<InputStreamResource> content(@PathVariable Long id) {
		var content = evidenceService.load(id);
		HttpHeaders headers = new HttpHeaders();
		headers.setContentDisposition(ContentDisposition.attachment().filename(content.fileName()).build());
		headers.setCacheControl(CacheControl.noStore());
		headers.set("X-Content-Type-Options", "nosniff");
		MediaType mediaType;
		try {
			mediaType = MediaType.parseMediaType(content.contentType());
		}
		catch (IllegalArgumentException exception) {
			mediaType = MediaType.APPLICATION_OCTET_STREAM;
		}
		return ResponseEntity.ok().headers(headers).contentType(mediaType)
				.contentLength(content.size()).body(new InputStreamResource(content.inputStream()));
	}
}
