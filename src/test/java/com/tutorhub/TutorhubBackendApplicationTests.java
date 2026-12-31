package com.tutorhub;

import static org.assertj.core.api.Assertions.assertThat;

import com.tutorhub.auth.repository.UserRepository;
import com.tutorhub.demo.DemoData;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest
class TutorhubBackendApplicationTests {

	@Autowired
	private UserRepository users;

	@Test
	void startsWithoutSampleAccountsUnlessAsked() {
		assertThat(users.existsByEmail(DemoData.OWNER)).isFalse();
	}

}
