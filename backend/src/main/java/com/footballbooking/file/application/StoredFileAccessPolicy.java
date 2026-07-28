package com.footballbooking.file.application;

import com.footballbooking.file.domain.StoredFilePurpose;

/**
 * Feature modules register a bean for attached-file access. Temporary files are
 * always restricted to their uploader before these policies are consulted.
 */
public interface StoredFileAccessPolicy {

	boolean supports(StoredFilePurpose purpose);

	boolean canAccess(Long userId, StoredFileDescriptor file);
}
