package com.footballbooking.stadium.api;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.footballbooking.stadium.application.StadiumService;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/owner/stadiums")
public class OwnerStadiumController {

	private final StadiumService stadiumService;

	public OwnerStadiumController(StadiumService stadiumService) {
		this.stadiumService = stadiumService;
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	public ResponseEntity<StadiumResponse> create(
			@Valid @RequestBody CreateStadiumRequest request) {
		return ResponseEntity.status(HttpStatus.CREATED).body(stadiumService.create(request));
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
