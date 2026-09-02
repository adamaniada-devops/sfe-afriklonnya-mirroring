package com.afriklonnya.sfe.dev.backend.dtos.user;

import com.afriklonnya.sfe.dev.backend.dtos.AbstractAuditingDTO;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.UUID;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class UserResponseDTO extends AbstractAuditingDTO {

    private String firstName;
    private String lastName;
    private String username;
    private String email;
    private String phone;
    private UUID profileId;
}
