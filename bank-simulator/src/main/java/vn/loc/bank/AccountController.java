package vn.loc.bank;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/** Tells whose account a number is. The same number always has the same owner, and numbers that end in 00 have none. */
@RestController
class AccountController {

    private static final String[] FAMILY = {"NGUYEN", "TRAN", "LE", "PHAM", "HOANG", "VU", "DANG", "BUI", "DO", "NGO"};
    private static final String[] MIDDLE = {"THI", "VAN", "NGOC", "MINH", "THU", "DUC", "QUOC", "THANH"};
    private static final String[] GIVEN = {"MAI", "ANH", "HUNG", "PHUONG", "TUAN", "HOA", "LINH", "NAM", "TRANG", "KHOA", "VY", "SON"};

    record Owner(String name) {
    }

    @GetMapping("/accounts/{bank}/{accountNo}")
    Owner owner(@PathVariable String bank, @PathVariable String accountNo) {
        if (accountNo.endsWith("00")) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        int seed = (bank + accountNo).hashCode();
        return new Owner(pick(FAMILY, seed) + " " + pick(MIDDLE, seed / 31) + " " + pick(GIVEN, seed / 997));
    }

    private static String pick(String[] names, int seed) {
        return names[Math.floorMod(seed, names.length)];
    }
}
