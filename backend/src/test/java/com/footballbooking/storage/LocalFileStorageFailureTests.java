package com.footballbooking.storage;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.web.multipart.MultipartFile;

class LocalFileStorageFailureTests {
	@TempDir Path directory;

	@Test
	void onlyGeneratedKeysCanAddressFiles() throws Exception {
		var service = new LocalFileStorageService(new FileStorageProperties(directory.toString()));
		var file = new org.springframework.mock.web.MockMultipartFile("file", "image.jpg", "image/jpeg", new byte[]{42});
		String key = service.store(file).storageKey();
		try (InputStream input = service.load(key).inputStream()) {
			assertThat(input.read()).isEqualTo(42);
		}
		Path retained = directory.resolve(".restore-active").resolve("previous").resolve(key);
		Files.createDirectories(retained.getParent());
		Files.copy(directory.resolve(key), retained);
		for (String invalid : new String[]{".restore-active/previous/" + key, "./" + key, directory.resolve(key).toString(), "."}) {
			assertThatThrownBy(() -> service.load(invalid)).isInstanceOf(IllegalArgumentException.class);
			assertThatThrownBy(() -> service.delete(invalid)).isInstanceOf(IllegalArgumentException.class);
		}
		service.delete(key);
		assertThat(directory.resolve(key)).doesNotExist();
		assertThat(Files.readAllBytes(retained)).containsExactly((byte) 42);
	}

	@Test
	void removesPartialFileWhenInputFails() throws Exception {
		var service = new LocalFileStorageService(new FileStorageProperties(directory.toString()));
		MultipartFile file = mock(MultipartFile.class);
		when(file.getOriginalFilename()).thenReturn("image.jpg");
		when(file.getInputStream()).thenReturn(new InputStream() {
			private boolean first = true;
			@Override public int read() throws IOException { throw new IOException("Read failed"); }
			@Override public int read(byte[] buffer, int offset, int length) throws IOException {
				if (!first) throw new IOException("Read failed after partial write");
				first = false;
				buffer[offset] = 1;
				return 1;
			}
		});
		assertThatThrownBy(() -> service.store(file)).isInstanceOf(IOException.class);
		try (var files = Files.list(directory)) { assertThat(files).isEmpty(); }
	}
}
