package sn.oas.facturation.features.activityLog.service;

import org.springframework.data.domain.Page;
import sn.oas.facturation.features.activityLog.data.entity.ActivityLog;
import sn.oas.facturation.features.activityLog.dto.ActivityLogSearchCriteria;

import java.util.List;

public interface ActivityLogService {

    /** Enregistre une entrée de journal (asynchrone : ne ralentit pas la requête). */
    void record(ActivityLog log);

    /**
     * Recherche dans le journal, limitée au périmètre de l'utilisateur courant :
     * SUPER_AGENT voit tout, MASTER ne voit que son garage (hors actions des super agents).
     */
    Page<ActivityLog> search(ActivityLogSearchCriteria criteria, int page, int size);

    ActivityLog getById(Long id);

    List<String> listModules();
}
