package sn.oas.facturation.config;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.annotation.Before;
import org.hibernate.Filter;
import org.hibernate.Session;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import sn.oas.facturation.shared.tenant.GarageContextPolicy;

@Aspect
@Component
public class GarageFilterAspect {

    @PersistenceContext
    private EntityManager entityManager;

    @Before("execution(* sn.oas.facturation..*Repository.*(..))")
    public void enableGarageFilter() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        Long garageId = GarageContextPolicy.filterGarageId(auth, getGarageIdHeader());
        if (garageId == null) {
            return;
        }

        Session session = entityManager.unwrap(Session.class);
        Filter filter = session.enableFilter("garageFilter");
        filter.setParameter("garageId", garageId);
    }

    private String getGarageIdHeader() {
        if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attributes) {
            return attributes.getRequest().getHeader("X-Garage-ID");
        }
        return null;
    }

}
