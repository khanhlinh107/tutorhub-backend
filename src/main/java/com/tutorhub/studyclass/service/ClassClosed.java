package com.tutorhub.studyclass.service;

import com.tutorhub.common.security.CurrentUser;
import com.tutorhub.studyclass.entity.StudyClass;

/** Published in the closing transaction while the class is locked, so its later lessons end together with it. */
public record ClassClosed(CurrentUser user, StudyClass studyClass) {
}
