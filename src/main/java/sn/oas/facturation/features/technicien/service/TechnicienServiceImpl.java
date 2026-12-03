package sn.oas.facturation.features.technicien.service;

import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import sn.oas.facturation.features.user.service.GarageAccess;
import sn.oas.facturation.features.auth.dto.request.RegisterRequest;
import sn.oas.facturation.features.user.repository.UserRepository;
import sn.oas.facturation.features.auth.service.AuthService;
import sn.oas.facturation.features.garage.data.entity.Garage;
import sn.oas.facturation.features.garage.repository.GarageRepository;
import sn.oas.facturation.features.technicien.data.entity.Technicien;
import sn.oas.facturation.features.technicien.data.enums.SpecialiteTechnicien;
import sn.oas.facturation.features.technicien.dto.TechnicienRequest;
import sn.oas.facturation.features.technicien.repository.TechnicienRepository;
import sn.oas.facturation.features.user.data.entity.User;
import sn.oas.facturation.features.user.data.enums.TypeUser;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

import java.util.List;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class TechnicienServiceImpl implements TechnicienService {

    private final TechnicienRepository technicienRepository;
    private final UserRepository userRepository;
    private final GarageRepository garageRepository;
    private final AuthService authService;

    @Override
    public Page<Technicien> getAllTechniciens(int page, int size) {
        return getAllTechniciens(null, null, page, size);
    }

    @Override
    public Page<Technicien> getAllTechniciens(String keyword, SpecialiteTechnicien specialite, int page, int size) {
        boolean hasKeyword = keyword != null && !keyword.trim().isEmpty();
        boolean hasSpecialite = specialite != null;

        if (hasKeyword && hasSpecialite) {
            Pageable pageable = PageRequest.of(page, size, org.springframework.data.domain.Sort.by("id").descending());
            return technicienRepository.searchTechniciensWithSpecialite(keyword.trim(), specialite, pageable);
        } else if (hasSpecialite) {
            Pageable pageable = PageRequest.of(page, size);
            return technicienRepository.findBySpecialite(specialite, pageable);
        } else if (hasKeyword) {
            return searchTechniciens(keyword.trim(), page, size);
        } else {
            Pageable pageable = PageRequest.of(page, size);
            return technicienRepository.findAll(pageable);
        }
    }

    @Override
    public List<Technicien> getAllTechniciens() {
        return technicienRepository.findAll();
    }

    @Override
    public List<Technicien> getAllTechniciens(SpecialiteTechnicien specialite) {
        if (specialite == null) {
            return technicienRepository.findAll();
        }
        return technicienRepository.findBySpecialite(specialite);
    }

    @Override
    public Optional<Technicien> getTechnicienById(Long id) {
        return technicienRepository.findById(id).map(GarageAccess::inCurrentGarage);
    }

    @Override
    public List<Technicien> searchTechniciens(String keyword) {
        return technicienRepository.searchTechniciens(keyword);
    }

    @Override
    public Page<Technicien> searchTechniciens(String keyword, int page, int size) {
        Pageable pageable = PageRequest.of(page, size, org.springframework.data.domain.Sort.by("id").descending());
        return technicienRepository.searchTechniciens(keyword, pageable);
    }

    @Transactional
    @Override
    public void createTechnicien(TechnicienRequest request) {
        // Délègue à AuthServiceImpl.register(), point d'entrée commun à tous les types
        // d'utilisateurs (Client/Agent/Technicien) — cf. spec technicien.
        RegisterRequest registerRequest = new RegisterRequest(
                null,
                request.getPhone(),
                request.getUsername(),
                request.getFirstName(),
                request.getLastName(),
                request.getEmail(),
                request.getPassword(),
                request.getPassword(), // confirmPassword
                TypeUser.TECHNICIEN,
                null,
                request.getGarageId(),
                request.getAdresse(),
                request.getSpecialite(),
                null,
                null,
                null,
                null,
                null,
                null
        );
        authService.register(registerRequest);
    }

    @Transactional
    @Override
    public Technicien updateTechnicien(Long id, TechnicienRequest request) {
        Technicien technicien = technicienRepository.findById(id).map(GarageAccess::inCurrentGarage)
                .orElseThrow(() -> new RuntimeException("Technicien non trouvé"));

        if (request.getPhone() != null) technicien.setPhone(request.getPhone());
        if (request.getFirstName() != null) technicien.setFirstName(request.getFirstName());
        if (request.getLastName() != null) technicien.setLastName(request.getLastName());
        if (request.getEmail() != null) technicien.setEmail(request.getEmail());
        if (request.getAdresse() != null) technicien.setAdresse(request.getAdresse());
        if (request.getSpecialite() != null) technicien.setSpecialite(request.getSpecialite());
        if (request.getGarageId() != null) {
            Garage garage = garageRepository.findById(request.getGarageId())
                    .orElseThrow(() -> new IllegalArgumentException("Garage non trouvé"));
            if (SecurityContextHolder.getContext().getAuthentication().getPrincipal()
                    instanceof sn.oas.facturation.features.user.data.entity.Agent agent
                    && agent.getRole() != sn.oas.facturation.features.user.data.enums.Role.SUPER_AGENT
                    && !garage.getId().equals(technicien.getGarage().getId())) {
                throw new org.springframework.security.access.AccessDeniedException("Le garage du compte ne peut pas être modifié.");
            }
            technicien.setGarage(garage);
        }

        return technicienRepository.save(technicien);
    }

    @Transactional
    @Override
    public void deleteTechnicien(Long id) {
        Technicien technicien = technicienRepository.findById(id).map(GarageAccess::inCurrentGarage)
                .orElseThrow(() -> new RuntimeException("Technicien non trouvé"));
        technicienRepository.delete(technicien);
    }

    @Override
    public Technicien getTechnicienConnecte() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        String username = auth.getName();
        User user = userRepository.findByUsername(username)
                .or(() -> userRepository.findByEmail(username))
                .orElseThrow(() -> new RuntimeException("Utilisateur connecté introuvable"));
        if (!(user instanceof Technicien technicien)) {
            throw new IllegalStateException("Cette opération requiert un compte Technicien");
        }
        return technicien;
    }
}
