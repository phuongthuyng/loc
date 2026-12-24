package vn.loc.staff;

import java.util.Map;
import java.util.Set;

/** Implemented by the module that owns the target. Both methods run in the transaction that saves the decision. */
public interface ApprovalHandler {

    Set<String> actions();

    /** Carries the request out. Throwing leaves it pending. The result is shown once to the approver and never saved. */
    Map<String, String> approved(Approval approval, Staff approver);

    default void notApproved(Approval approval) {
    }
}
