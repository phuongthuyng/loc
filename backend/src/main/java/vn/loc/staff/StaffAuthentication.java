package vn.loc.staff;

import java.util.List;
import org.springframework.security.authentication.AbstractAuthenticationToken;

class StaffAuthentication extends AbstractAuthenticationToken {

    private final Staff staff;

    StaffAuthentication(Staff staff) {
        super(List.of());
        this.staff = staff;
        setAuthenticated(true);
    }

    @Override
    public Staff getPrincipal() {
        return staff;
    }

    @Override
    public Object getCredentials() {
        return null;
    }
}
