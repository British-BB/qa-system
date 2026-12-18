package com.campus.qa.dto;

import lombok.Data;

@Data
public class UserUpdateRequest {
    private String realName;
    private String role;
    private String email;
}
