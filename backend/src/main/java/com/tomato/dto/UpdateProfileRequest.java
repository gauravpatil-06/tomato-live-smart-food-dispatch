package com.tomato.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Editable profile fields only.
 * Email, role, password, capacity, and account status are intentionally excluded.
 */
public class UpdateProfileRequest
{
    @NotBlank(message = "Full name is required")
    @Size(min = 2, max = 80, message = "Full name must be between 2 and 80 characters")
    private String name;

    @Pattern(
            regexp = "^$|^[+]?[0-9][0-9\\s-]{6,18}$",
            message = "Enter a valid phone number (7 to 19 digits)"
    )
    private String phone;

    @Size(max = 250, message = "Address must be at most 250 characters")
    private String address;

    public String getName()
    {
        return name;
    }

    public void setName(String name)
    {
        this.name = name;
    }

    public String getPhone()
    {
        return phone;
    }

    public void setPhone(String phone)
    {
        this.phone = phone;
    }

    public String getAddress()
    {
        return address;
    }

    public void setAddress(String address)
    {
        this.address = address;
    }
}
