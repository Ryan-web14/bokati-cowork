package com.sni.bokaticowork.security.admin.user.service.interfaces;

import com.sni.bokaticowork.core.templateResponse.PaginatedResponse;
import com.sni.bokaticowork.security.admin.user.dto.request.AdminCreateUserRequest;
import com.sni.bokaticowork.security.admin.user.dto.request.AdminResetUserPasswordRequest;
import com.sni.bokaticowork.security.admin.user.dto.request.AdminUpdateUserRequest;
import com.sni.bokaticowork.security.admin.user.dto.response.AdminUserResponse;
import org.springframework.data.domain.Pageable;

public interface UserAdminService {
    AdminUserResponse createUser(AdminCreateUserRequest request, String assignedBy);
    default PaginatedResponse<AdminUserResponse> list(String email, Boolean enabled, Boolean locked, Boolean deleted, Pageable pageable) {
        return list(email, enabled, locked, deleted, null, pageable);
    }

    /** {@code kind} (05/12/2026) : STAFF (comptes de l'equipe), CLIENT (les autres), vide : tous. */
    PaginatedResponse<AdminUserResponse> list(String email, Boolean enabled, Boolean locked, Boolean deleted, String kind, Pageable pageable);
    java.util.List<AdminUserResponse> searchByName(String query);
    AdminUserResponse getByCode(String userCode);
    AdminUserResponse getByEmail(String email);
    AdminUserResponse update(String userCode, AdminUpdateUserRequest request, String assignedBy);
    AdminUserResponse activate(String userCode);
    AdminUserResponse deactivate(String userCode);
    AdminUserResponse unlock(String userCode);
    AdminUserResponse resetPassword(String userCode, AdminResetUserPasswordRequest request);
    void initiatePasswordReset(String userId, String actor);
    void archive(String userCode);
}
