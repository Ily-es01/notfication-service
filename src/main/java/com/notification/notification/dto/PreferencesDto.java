package com.notification.notification.dto;

import jakarta.validation.constraints.NotNull;

/** Corps de PUT /moi/preferences : {"emailActif": false}. */
public record PreferencesDto(@NotNull Boolean emailActif) {
}