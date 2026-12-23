package lk.aasana.auth.service;

import lk.aasana.auth.dto.AuthDtos.ProfileUpdate;
import lk.aasana.auth.dto.AuthDtos.UserPage;
import lk.aasana.auth.dto.AuthDtos.UserView;
import lk.aasana.auth.entity.UserAccount;
import lk.aasana.auth.repository.UserRepository;
import lk.aasana.common.exception.DomainExceptions.ConflictException;
import lk.aasana.common.exception.DomainExceptions.InvalidRequestException;
import lk.aasana.common.exception.DomainExceptions.ResourceNotFoundException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Clock;
import java.util.Set;
import java.util.UUID;

import static lk.aasana.common.constants.SecurityRoleConstants.ROLE_ADMIN;
import static lk.aasana.common.constants.SecurityRoleConstants.ROLE_ATTENDEE;
import static lk.aasana.common.constants.SecurityRoleConstants.ROLE_ORGANIZER;
import static lk.aasana.common.constants.SecurityRoleConstants.ROLE_VENUE_STAFF;

@Service
public class UserService {
    private static final Set<String> MANAGED_ROLES = Set.of(ROLE_ATTENDEE, ROLE_ORGANIZER, ROLE_VENUE_STAFF);
    private final UserRepository users;
    private final Clock clock;

    public UserService(UserRepository users, Clock clock) {
        this.users = users;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public UserView profile(UUID id) {
        var account = users.findById(id).orElseThrow(UserService::missing);
        requireEnabled(account);
        return UserView.of(account);
    }

    @Transactional
    public UserView updateProfile(UUID id, ProfileUpdate update) {
        var account = users.findByIdForUpdate(id).orElseThrow(UserService::missing);
        requireEnabled(account);
        String name = update.fullName() == null ? account.getFullName() : update.fullName().strip();
        if (name.isEmpty()) {
            throw new InvalidRequestException("Full name must not be blank.");
        }
        String phone = account.getPhoneNumber();
        if (update.phoneNumber() != null) {
            if (update.phoneNumber().isNull()) {
                phone = null;
            } else if (update.phoneNumber().isTextual() && update.phoneNumber().textValue().length() <= 30) {
                phone = update.phoneNumber().textValue().strip();
                if (phone.isEmpty()) {
                    phone = null;
                }
            } else {
                throw new InvalidRequestException("Phone number must be null or a string of at most 30 characters.");
            }
        }
        account.updateProfile(name, phone, clock.instant());
        return UserView.of(account);
    }

    @Transactional(readOnly = true)
    public UserPage users(int page, int size) {
        var request = PageRequest.of(page, size, Sort.by("createdAt", "id").descending());
        if (request.getOffset() > Integer.MAX_VALUE) {
            throw new InvalidRequestException("The requested page offset is too large.");
        }
        var result = users.findAll(request).map(UserView::of);
        return new UserPage(result.getContent(), result.getNumber(), result.getSize(), result.getTotalElements(), result.getTotalPages());
    }

    @Transactional
    public UserView changeRole(UUID id, String role) {
        if (!MANAGED_ROLES.contains(role)) {
            throw new InvalidRequestException("Role must be ROLE_ATTENDEE, ROLE_ORGANIZER, or ROLE_VENUE_STAFF.");
        }
        var account = users.findByIdForUpdate(id).orElseThrow(UserService::missing);
        if (ROLE_ADMIN.equals(account.getRole())) {
            throw new ConflictException("Administrator roles are managed outside this endpoint.");
        }
        account.changeRole(role, clock.instant());
        return UserView.of(account);
    }

    private static void requireEnabled(UserAccount account) {
        if (!account.isEnabled()) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "The account is unavailable.");
        }
    }

    private static ResourceNotFoundException missing() {
        return new ResourceNotFoundException("User was not found.");
    }
}
