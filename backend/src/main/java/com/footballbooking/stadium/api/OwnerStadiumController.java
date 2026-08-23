package com.footballbooking.stadium.api;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.footballbooking.stadium.application.StadiumCoverImageService;
import com.footballbooking.stadium.application.StadiumDiagramService;
import com.footballbooking.stadium.application.StadiumService;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/owner/stadiums")
public class OwnerStadiumController {

	private final StadiumService stadiumService;
	private final StadiumCoverImageService coverImageService;
	private final StadiumDiagramService diagramService;

	public OwnerStadiumController(
			StadiumService stadiumService,
			StadiumCoverImageService coverImageService,
			StadiumDiagramService diagramService) {
		this.stadiumService = stadiumService;
		this.coverImageService = coverImageService;
		this.diagramService = diagramService;
	}

	@GetMapping
	public List<StadiumResponse> listMine() {
		return stadiumService.listMine();
	}

	@GetMapping("/{id}")
	public StadiumResponse getMine(@PathVariable Long id) {
		return stadiumService.getMine(id);
	}

	@PutMapping("/{id}")
	public StadiumResponse update(
			@PathVariable Long id,
			@Valid @RequestBody UpsertStadiumRequest request) {
		return stadiumService.update(id, request);
	}

	@PutMapping(value = "/{id}/cover-image", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
	public StadiumResponse replaceCoverImage(
			@PathVariable Long id,
			@RequestPart("image") MultipartFile image) {
		return coverImageService.replace(id, image);
	}

	@DeleteMapping("/{id}/cover-image")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public void removeCoverImage(@PathVariable Long id) {
		coverImageService.remove(id);
	}

	@PutMapping(value = "/{id}/diagram", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
	public StadiumResponse replaceDiagram(
			@PathVariable Long id,
			@RequestPart("image") MultipartFile image) {
		return diagramService.replace(id, image);
	}

	@DeleteMapping("/{id}/diagram")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public void removeDiagram(@PathVariable Long id) {
		diagramService.remove(id);
	}

	@PatchMapping("/{id}/status")
	public StadiumResponse changeStatus(
			@PathVariable Long id,
			@Valid @RequestBody ChangeStadiumStatusRequest request) {
		return stadiumService.changeStatus(id, request);
	}

	@DeleteMapping("/{id}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public ResponseEntity<Void> deactivate(@PathVariable Long id) {
		stadiumService.deactivate(id);
		return ResponseEntity.noContent().build();
	}
}
