package bg.assetmanager.security.rbac;

import bg.assetmanager.domain.user.User;
import org.springframework.security.access.PermissionEvaluator;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;

import java.io.Serializable;

@Component
public class AssetPermissionEvaluator implements PermissionEvaluator {

    @Override
    public boolean hasPermission(Authentication auth, Object targetDomainObject, Object permission) {
        return checkPermission(auth, permission.toString());
    }

    @Override
    public boolean hasPermission(Authentication auth, Serializable targetId, String targetType, Object permission) {
        return checkPermission(auth, permission.toString());
    }

    private boolean checkPermission(Authentication auth, String permission) {
        if (auth == null || !(auth.getPrincipal() instanceof User user)) {
            return false;
        }
        return user.getAllPermissions().contains(permission);
    }
}
