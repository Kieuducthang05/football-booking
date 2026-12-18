package com.footballbooking.stadium.api;

import java.nio.charset.StandardCharsets;

import org.springframework.core.io.InputStreamResource;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.footballbooking.file.application.AuthorizedStoredFileContent;
import com.footballbooking.stadium.application.StadiumCoverImageService;

@RestController
@RequestMapping("/api/public/stadiums")
public class PublicStadiumCoverImageController {

	private final StadiumCoverImageService coverImageService;

	public PublicStadiumCoverImageController(StadiumCoverImageService coverImageService) {
		this.coverImageService = coverImageService;
	}

	@GetMapping("/{stadiumId}/cover-image")
	public ResponseEntity<InputStreamResource> content(@PathVariable Long stadiumId) {
		AuthorizedStoredFileContent authorized = coverImageService.loadPublic(stadiumId);
		HttpHeaders headers = new HttpHeaders();
		headers.setContentDisposition(ContentDisposition.inline()
				.filename(authorized.metadata().originalFileName(), StandardCharsets.UTF_8)
				.build());
		headers.setCacheControl(CacheControl.noCache().mustRevalidate());
		headers.set("X-Content-Type-Options", "nosniff");
		headers.setETag('"' + authorized.metadata().checksumSha256() + '"');
		return ResponseEntity.ok()
				.headers(headers)
				.contentType(MediaType.parseMediaType(authorized.metadata().contentType()))
				.contentLength(authorized.content().size())
				.body(new InputStreamResource(authorized.content().inputStream()));
	}
}
