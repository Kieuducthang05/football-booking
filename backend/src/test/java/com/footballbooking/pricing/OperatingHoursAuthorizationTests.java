package com.footballbooking.pricing;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import com.footballbooking.common.exception.ResourceNotFoundException;
import com.footballbooking.config.security.CurrentUserProvider;
import com.footballbooking.pricing.application.OperatingHoursService;
import com.footballbooking.pricing.infrastructure.StadiumOperatingHoursRepository;
import com.footballbooking.stadium.domain.StadiumStatus;
import com.footballbooking.stadium.infrastructure.StadiumRepository;

class OperatingHoursAuthorizationTests {
	final StadiumOperatingHoursRepository hours = mock(StadiumOperatingHoursRepository.class);
	final StadiumRepository stadiums = mock(StadiumRepository.class);
	final CurrentUserProvider current = mock(CurrentUserProvider.class);
	final OperatingHoursService service = new OperatingHoursService(hours, stadiums, current);
	OperatingHoursAuthorizationTests() { when(current.requireUserId()).thenReturn(7L); }

	@Test void nonOwnerCannotReadSchedule() {
		when(stadiums.findByIdAndOwnerId(9L, 7L)).thenReturn(Optional.empty());
		assertThatThrownBy(() -> service.getOwner(9L)).isInstanceOf(ResourceNotFoundException.class);
		verifyNoInteractions(hours);
	}
	@Test void nonOwnerCannotReplaceOrDeleteSchedule() {
		when(stadiums.findByIdAndOwnerId(9L, 7L)).thenReturn(Optional.empty());
		assertThatThrownBy(() -> service.replace(9L, null)).isInstanceOf(ResourceNotFoundException.class);
		verifyNoInteractions(hours);
	}
	@Test void inactiveOrMissingStadiumHasNoPublicSchedule() {
		when(stadiums.findByIdAndStatus(9L, StadiumStatus.ACTIVE)).thenReturn(Optional.empty());
		assertThatThrownBy(() -> service.getPublic(9L)).isInstanceOf(ResourceNotFoundException.class);
		verifyNoInteractions(hours);
	}
}
