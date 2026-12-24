package com.staffdesk.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.staffdesk.service.BusinessRuleException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;

/** Alan nesnelerinin durum geçiş kuralları (veritabanı gerektirmez). */
class StateMachineTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2035, 1, 1, 9, 0);

    private LeaveRequest pendingLeave() {
        Employee e = new Employee("S1", "Ali Veli", "ali@test.local", "x", Role.EMPLOYEE, null, null,
                LocalDate.of(2020, 1, 1), NOW);
        return new LeaveRequest(e, LeaveType.ANNUAL, LocalDate.of(2035, 1, 8), LocalDate.of(2035, 1, 9), 2, null, NOW);
    }

    @Test
    void pendingLeaveCanBeApprovedOnce() {
        LeaveRequest l = pendingLeave();
        l.approve(7L, null, NOW);

        assertThat(l.getStatus()).isEqualTo(LeaveStatus.APPROVED);
        assertThat(l.getDecidedBy()).isEqualTo(7L);
        assertThatThrownBy(() -> l.approve(7L, null, NOW)).isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(() -> l.reject(7L, null, NOW)).isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(() -> l.cancel(NOW)).isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void rejectedLeaveCannotBeApproved() {
        LeaveRequest l = pendingLeave();
        l.reject(7L, null, NOW);

        assertThat(l.getStatus()).isEqualTo(LeaveStatus.REJECTED);
        assertThatThrownBy(() -> l.approve(7L, null, NOW)).isInstanceOf(BusinessRuleException.class);
    }
}
