package pl.pb.tas.teaching_allocation_system.exceptions;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ApplicationExceptionTest {

	@Test
	@DisplayName("Common errors have the right code and a message without ids (SF-55)")
	void commonErrors() {
		assertError(ApplicationException.notFound("study program"), ErrorCode.NOT_FOUND, "Study program not found.");
		assertError(ApplicationException.conflict("Nope."), ErrorCode.CONFLICT, "Nope.");
		assertError(ApplicationException.staleVersion("course"), ErrorCode.CONFLICT,
				"The course was changed by someone else. Reload it and try again.");
		assertError(ApplicationException.alreadyExists("teacher", "email"), ErrorCode.CONFLICT,
				"Teacher with this email already exists.");
		assertError(ApplicationException.alreadyInState("offering", "OPEN"), ErrorCode.CONFLICT,
				"Offering is already OPEN.");
	}

	private static void assertError(ApplicationException error, ErrorCode code, String message) {
		assertThat(error.getErrorCode()).isEqualTo(code);
		assertThat(error.getMessage()).isEqualTo(message);
		assertThat(error.getFieldErrors()).isEmpty();
	}
}
