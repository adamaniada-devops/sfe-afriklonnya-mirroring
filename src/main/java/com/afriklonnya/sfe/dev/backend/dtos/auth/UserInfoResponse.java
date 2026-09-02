package com.afriklonnya.sfe.dev.backend.dtos.auth;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Set;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UserInfoResponse {
    private UUID id;
    private String username;
    private String email;
    private String phone;
    private Boolean active;
    private String profileName;
    private Set<String> permissions;
}
