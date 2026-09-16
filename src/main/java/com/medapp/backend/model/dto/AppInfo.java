package com.medapp.backend.model.dto;

/**
 * Basic application information exposed by the home endpoint.
 */
public record AppInfo(String name, String version, String status) {
}
