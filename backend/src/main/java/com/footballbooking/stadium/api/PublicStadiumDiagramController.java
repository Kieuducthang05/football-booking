package com.footballbooking.stadium.api;

import java.time.Duration;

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
import com.footballbooking.stadium.application.StadiumDiagramService;

@RestController
@RequestMapping("/api/public/stadiums")
public class PublicStadiumDiagramController {

	private final StadiumDiagramService diagramService;

	public PublicStadiumDiagramController(StadiumDiagramService diagramService) {
		this.diagramService = diagramService;
	}

	@GetMapping("/{stadiumId}/diagram")
	public ResponseEntity<InputStreamResource> content(@PathVariable Long stadiumId) {
		AuthorizedStoredFileContent authorized = diagramService.loadPublic(stadiumId);
		HttpHeaders headers = new HttpHeaders();
		headers.setContentDisposition(ContentDisposition.inline()
				.filename(authorized.metadata().originalFileName())
				.build());
		headers.setCacheControl(CacheControl.maxAge(Duration.ofDays(30)).cachePublic());
		headers.set("X-Content-Type-Options", "nosniff");
		headers.setETag('"' + authorized.metadata().checksumSha256() + '"');
		return ResponseEntity.ok()
				.headers(headers)
				.contentType(MediaType.parseMediaType(authorized.metadata().contentType()))
				.contentLength(authorized.content().size())
				.body(new InputStreamResource(authorized.content().inputStream()));
	}
}
