package lk.aasana.auth.dto;

import com.fasterxml.jackson.databind.JsonNode;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lk.aasana.auth.entity.AuthProvider;
import lk.aasana.auth.entity.UserAccount;

import java.util.List;
import java.util.UUID;

public final class AuthDtos {
    private AuthDtos() {
    }

    public record Register(@NotBlank @Email @Size(max = 255) String email,
                           @NotBlank @Size(min = 12, max = 72) String password,
                           @NotBlank @Size(max = 150) String fullName) {
    }

    public record Login(@NotBlank @Email @Size(max = 255) String email,
                        @NotBlank @Size(max = 72) String password) {
    }

    public record GoogleLogin(@NotBlank @Size(max = 8192) String idToken,
                              @Size(max = 72) String existingPassword) {
    }

    public record Refresh(@NotBlank @Pattern(regexp = "[A-Za-z0-9_-]{43}") String refreshToken) {
    }

    public record ProfileUpdate(@Size(max = 150) String fullName, JsonNode phoneNumber) {
    }

    public record RoleUpdate(@NotBlank @Size(max = 30) String role) {
    }

    public record Tokens(String accessToken, String refreshToken, UserView user) {
    }

    public record UserPage(List<UserView> content, int page, int size, long totalElements, int totalPages) {
        public UserPage {
            content = List.copyOf(content);
        }
    }

    public record UserView(UUID id, String email, String fullName, String phoneNumber, String avatarUrl,
                           AuthProvider authProvider, String role, boolean enabled) {
        public static UserView of(UserAccount account) {
            return new UserView(account.getId(), account.getEmail(), account.getFullName(), account.getPhoneNumber(),
                    account.getAvatarUrl(), account.getAuthProvider(), account.getRole(), account.isEnabled());
        }
    }
}
