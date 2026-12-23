package com.staffdesk;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.staffdesk.domain.Employee;
import com.staffdesk.domain.Role;
import com.staffdesk.repository.EmployeeRepository;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

class IzinKilitVeYilDevriTest extends ApiTestSupport {

    @Autowired EmployeeRepository employees;

    @Test
    void yilSiniriniAsanIzinHerYilinBakiyesindenKendiGunuKadarDuser() throws Exception {
        String birim = "Devir-" + SEQ.incrementAndGet();
        long d = idOf(call(post("/api/departments"), admin, java.util.Map.of("name", birim)));
        Emp e = newEmp("EMPLOYEE", d);
        // 2035: 24-28 ve 31 Aralık = 6 iş günü; 2036: 2-4 Ocak = 3 iş günü (1 Ocak tatil)
        long izin = requestLeave(e, "ANNUAL", "2035-12-24", "2036-01-04");
        call(post("/api/leaves/" + izin + "/approve"), admin, null).andExpect(status().isOk());

        call(get("/api/employees/" + e.id() + "/leave-balance?year=2035"), admin, null)
                .andExpect(jsonPath("$.used").value(6));
        call(get("/api/employees/" + e.id() + "/leave-balance?year=2036"), admin, null)
                .andExpect(jsonPath("$.used").value(3));
        String path = "$[?(@.department == '" + birim + "')].annualDaysUsed";
        call(get("/api/reports/leave-usage?year=2035"), admin, null).andExpect(jsonPath(path, hasItem(6)));
        call(get("/api/reports/leave-usage?year=2036"), admin, null).andExpect(jsonPath(path, hasItem(3)));
    }

    @Test
    void ikinciYilinBakiyesiYetmiyorsaYiliAsanTalepReddedilir() throws Exception {
        Emp e = newEmp("EMPLOYEE", newDepartment("DevirBakiye"), "2026-06-15", null); // 20 günlük hak
        requestLeave(e, "ANNUAL", "2036-01-14", "2036-02-08"); // 20 iş günü: 2036 hakkı biter
        call(post("/api/leaves"), e.token(), leave("ANNUAL", "2035-12-31", "2036-01-02"))
                .andExpect(status().isConflict());
    }

    @Test
    void esZamanliOnayVeIptaldenYalnizBiriBasarili() throws Exception {
        long d = newDepartment("Yaris");
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            for (int i = 0; i < 15; i++) {
                Emp e = newEmp("EMPLOYEE", d);
                long izin = requestLeave(e, "ANNUAL", "2035-03-05", "2035-03-06");
                CyclicBarrier basla = new CyclicBarrier(2);
                CompletableFuture<Integer> onay = CompletableFuture.supplyAsync(
                        () -> durum(basla, "/api/leaves/" + izin + "/approve", admin), pool);
                CompletableFuture<Integer> iptal = CompletableFuture.supplyAsync(
                        () -> durum(basla, "/api/leaves/" + izin + "/cancel", e.token()), pool);
                assertThat(List.of(onay.join(), iptal.join())).containsExactlyInAnyOrder(200, 409);
            }
        } finally {
            pool.shutdown();
        }
    }

    private int durum(CyclicBarrier basla, String url, String token) {
        try {
            basla.await();
            return call(post(url), token, null).andReturn().getResponse().getStatus();
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
    }

    @Test
    void sonAktifYoneticiPasifeAlinamaz() throws Exception {
        Employee yonetici = employees.findByEmailIgnoreCase("admin@test.local").orElseThrow();
        for (Employee diger : employees.findAll()) {
            if (diger.getRole() == Role.ADMIN && diger.isActive() && !diger.getId().equals(yonetici.getId())) {
                call(patch("/api/employees/" + diger.getId() + "/deactivate"), admin, null).andExpect(status().isOk());
            }
        }
        call(patch("/api/employees/" + yonetici.getId() + "/deactivate"), admin, null).andExpect(status().isConflict());
        assertThat(employees.findById(yonetici.getId()).orElseThrow().isActive()).isTrue();
    }
}
