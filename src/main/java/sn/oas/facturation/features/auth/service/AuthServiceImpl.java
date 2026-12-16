package sn.oas.facturation.features.auth.service;

import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import sn.oas.facturation.features.auth.dto.request.LoginRequest;
import sn.oas.facturation.features.auth.dto.request.RegisterRequest;
import sn.oas.facturation.features.auth.dto.response.AuthResponse;
import sn.oas.facturation.features.auth.data.entity.RefreshTokenSession;
import sn.oas.facturation.features.auth.data.repository.RefreshTokenSessionRepository;
import sn.oas.facturation.features.user.repository.UserRepository;
import sn.oas.facturation.features.client.data.entity.Client;
import sn.oas.facturation.features.client.data.enums.TypeClient;
import sn.oas.facturation.features.client.repository.ClientRepository;
import sn.oas.facturation.features.connectionHistory.service.ConnectionHistoryService;
import sn.oas.facturation.features.garage.data.entity.Garage;
import sn.oas.facturation.features.garage.repository.GarageRepository;
import sn.oas.facturation.features.notification.service.EmailService;
import sn.oas.facturation.features.notification.service.ClientEmailTemplateService;
import sn.oas.facturation.features.technicien.data.entity.Technicien;
import sn.oas.facturation.features.user.data.entity.Agent;
import sn.oas.facturation.features.user.data.entity.User;
import sn.oas.facturation.features.user.data.enums.Role;
import sn.oas.facturation.features.user.data.enums.TypeUser;
import sn.oas.facturation.features.user.service.UserService;
import sn.oas.facturation.security.JwtUtil;
import sn.oas.facturation.shared.tenant.GarageContextResolver;
import sn.oas.facturation.shared.validation.PasswordPolicy;
import java.time.Instant;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class AuthServiceImpl implements AuthService {

    private final AuthenticationManager authenticationManager;
    private final ConnectionHistoryService connectionHistoryService;
    private final HttpServletRequest httpRequest;
    private final UserService userService;
    private final PasswordEncoder passwordEncoder;
    private final JwtUtil jwtUtil;
    private final UserRepository userRepository;
    private final ClientRepository clientRepository;
    private final GarageRepository garageRepository;
    private final sn.oas.facturation.shared.documentNumber.DocumentNumberGeneratorService documentNumberGeneratorService;
    private final EmailService emailService;
    private final ClientEmailTemplateService clientEmailTemplateService;
    private final LoginRateLimiter loginRateLimiter;
    private final RefreshTokenSessionRepository refreshTokenSessionRepository;
    private final GarageContextResolver garageContextResolver;

    @org.springframework.beans.factory.annotation.Value("${app.jwt.refresh-expiration}")
    private long refreshExpirationMs;

    @Override
    public AuthResponse login(LoginRequest request) {
        String ip = connectionHistoryService.getClientIp(httpRequest);
        String username = request == null ? null : request.username();
        loginRateLimiter.assertAllowed(username, ip);

        try {
            Authentication authentication = authenticationManager.authenticate(
                    new UsernamePasswordAuthenticationToken(request.username(), request.password())
            );
            UserDetails userDetails = (UserDetails) authentication.getPrincipal();
            String accessToken = jwtUtil.generateToken(userDetails.getUsername());
            String refreshToken = issueRefreshToken(userDetails.getUsername(), UUID.randomUUID().toString());
            String role = userDetails.getAuthorities().stream()
                    .map(GrantedAuthority::getAuthority)
                    .findFirst()
                    .orElse("ROLE_USER");
            connectionHistoryService.saveConnectionLog(request.username(), ip, "SUCCESS");
            loginRateLimiter.recordSuccess(username);
            loginRateLimiter.recordSuccess(userDetails.getUsername());
            
            Long garageId = null;
            String garageName = null;
            User user = userRepository.findFirstByUsername(userDetails.getUsername())
                    .or(() -> userRepository.findFirstByEmail(userDetails.getUsername()))
                    .orElse(null);
            if (user instanceof Agent agent && agent.getGarage() != null) {
                garageId = agent.getGarage().getId();
                garageName = agent.getGarage().getNom();
            } else if (user instanceof sn.oas.facturation.features.technicien.data.entity.Technicien technicien && technicien.getGarage() != null) {
                garageId = technicien.getGarage().getId();
                garageName = technicien.getGarage().getNom();
            }
            
            if (user != null && user.getEmail() != null
                    && loginRateLimiter.claimLoginNotification(userDetails.getUsername())) {
                emailService.sendHtmlEmail(user.getEmail(), "Nouvelle connexion à votre compte OAS",
                        clientEmailTemplateService.nouvelleConnexion(user.getFirstName(), ip));
            }
            
            return AuthResponse.of(accessToken, refreshToken, userDetails.getUsername(), role, garageId, garageName).withPermissions(user);
        } catch (AuthenticationException e) {
            connectionHistoryService.saveConnectionLog(request.username(), ip, "FAILED");
            loginRateLimiter.recordFailure(username);
            throw new BadCredentialsException("Username ou mot de passe incorrect");
        }
    }

    @Override
    @Transactional(noRollbackFor = BadCredentialsException.class)
    public AuthResponse refreshToken(String currentRefreshToken) {
        if (currentRefreshToken == null || currentRefreshToken.isBlank() || !jwtUtil.isRefreshToken(currentRefreshToken)) {
            throw new BadCredentialsException("Refresh token invalide ou expiré");
        }

        String username = jwtUtil.getUsernameFromToken(currentRefreshToken);
        String tokenId = jwtUtil.getRefreshTokenId(currentRefreshToken);
        String familyId = jwtUtil.getRefreshTokenFamilyId(currentRefreshToken);
        Instant now = Instant.now();
        var session = refreshTokenSessionRepository.findByTokenIdAndFamilyId(tokenId, familyId)
                .orElseThrow(() -> new BadCredentialsException("Refresh token invalide ou révoqué"));
        if (!session.getUsername().equals(username)) {
            throw new BadCredentialsException("Refresh token invalide ou révoqué");
        }

        if (refreshTokenSessionRepository.consumeIfActive(tokenId, now) != 1) {
            boolean wasConsumed = refreshTokenSessionRepository.findByTokenIdAndFamilyId(tokenId, familyId)
                    .map(consumedSession -> consumedSession.getConsumedAt() != null)
                    .orElse(false);
            if (wasConsumed) {
                refreshTokenSessionRepository.revokeFamily(familyId, now);
            }
            throw new BadCredentialsException("Refresh token déjà utilisé ou révoqué");
        }

        User user = userRepository.findFirstByUsername(username)
                .or(() -> userRepository.findFirstByEmail(username))
                .orElseThrow(() -> new BadCredentialsException("Utilisateur introuvable"));

        if (!user.isEnabled()) {
            throw new BadCredentialsException("Compte utilisateur désactivé");
        }

        String newAccessToken = jwtUtil.generateToken(user.getUsername());
        String newRefreshToken = issueRefreshToken(user.getUsername(), familyId);
        String role = user.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .findFirst()
                .orElse("ROLE_USER");

        Long garageId = null;
        String garageName = null;
        if (user instanceof Agent agent && agent.getGarage() != null) {
            garageId = agent.getGarage().getId();
            garageName = agent.getGarage().getNom();
        } else if (user instanceof sn.oas.facturation.features.technicien.data.entity.Technicien technicien && technicien.getGarage() != null) {
            garageId = technicien.getGarage().getId();
            garageName = technicien.getGarage().getNom();
        }

        return AuthResponse.of(newAccessToken, newRefreshToken, user.getUsername(), role, garageId, garageName).withPermissions(user);
    }

    @Override
    @Transactional
    public void revokeRefreshToken(String currentRefreshToken) {
        if (currentRefreshToken == null || currentRefreshToken.isBlank()
                || !jwtUtil.isRefreshToken(currentRefreshToken)) return;
        refreshTokenSessionRepository.revokeFamily(
                jwtUtil.getRefreshTokenFamilyId(currentRefreshToken), Instant.now());
    }

    private String issueRefreshToken(String username, String familyId) {
        String tokenId = UUID.randomUUID().toString();
        String token = jwtUtil.generateRefreshToken(username, tokenId, familyId);
        refreshTokenSessionRepository.save(new RefreshTokenSession(
                tokenId, familyId, username, Instant.now().plusMillis(refreshExpirationMs)));
        return token;
    }

    @Override
    public void register(RegisterRequest request) {
        if (request.password() == null || request.confirmPassword() == null || !request.password().equals(request.confirmPassword())) {
            throw new IllegalArgumentException("Le mot de passe et la confirmation ne correspondent pas.");
        }
        PasswordPolicy.validate(request.password());
        TypeClient clientType = request.type() == TypeUser.CLIENT && request.typeClient() != null
                ? request.typeClient() : TypeClient.PARTICULIER;
        String email = clientType == TypeClient.ENTREPRISE && hasText(request.emailEntreprise())
                ? request.emailEntreprise().trim() : request.email();
        String phone = clientType == TypeClient.ENTREPRISE && hasText(request.telephoneEntreprise())
                ? request.telephoneEntreprise().trim() : request.phone();
        if (request.type() == TypeUser.CLIENT && clientType == TypeClient.ENTREPRISE) {
            requireText(request.raisonSociale(), "La raison sociale est obligatoire pour une entreprise.");
            requireText(request.numeroEntreprise(), "Le NINEA est obligatoire pour une entreprise.");
            requireText(email, "L'email de l'entreprise est obligatoire.");
            requireText(phone, "Le téléphone de l'entreprise est obligatoire.");
            requireText(request.adresseEntreprise(), "L'adresse de l'entreprise est obligatoire.");
            if (!email.contains("@")) throw new IllegalArgumentException("L'email de l'entreprise est invalide.");
        }
        if (userService.existsByUsername(request.username())) {
            throw new IllegalArgumentException("Username already in use: " + request.username());
        }
        if (email != null && !email.isEmpty() && userService.existsByEmail(email)) {
            throw new IllegalArgumentException("Email already in use: " + request.email());
        }
        if (phone != null && !phone.isEmpty() && userService.existsByPhone(phone)) {
            throw new IllegalArgumentException("Phone number already in use: " + request.phone());
        }
        User user;

        String matricule = request.matricule();
        if (request.type() == TypeUser.CLIENT && (matricule == null || matricule.trim().isEmpty() || userService.existsByMatricule(matricule))) {
            String maxMatricule = clientRepository.findMaxClientMatricule();
            long nextNumber = clientRepository.count() + 1;
            if (maxMatricule != null && maxMatricule.startsWith("CLT-")) {
                try {
                    String numStr = maxMatricule.substring(4);
                    nextNumber = Math.max(nextNumber, Long.parseLong(numStr) + 1);
                } catch (NumberFormatException ignored) {}
            }
            matricule = String.format("CLT-%05d", nextNumber);
            while (userService.existsByMatricule(matricule)) {
                nextNumber++;
                matricule = String.format("CLT-%05d", nextNumber);
            }
        }

        if (matricule != null && userService.existsByMatricule(matricule)) {
            throw new IllegalArgumentException("Matricule already in use: " + matricule);
        }

        if (request.type() == TypeUser.AGENT)
        {
            Garage garage = null;
            Authentication auth = SecurityContextHolder.getContext().getAuthentication();
            if (auth != null && auth.isAuthenticated() && !auth.getName().equals("anonymousUser")) {
                User currentUser = userRepository.findFirstByUsername(auth.getName())
                        .or(() -> userRepository.findFirstByEmail(auth.getName()))
                        .orElse(null);
                if (currentUser instanceof Agent currentAgent && currentAgent.getRole() == Role.MASTER) {
                    garage = currentAgent.getGarage();
                    if (garage == null) {
                        throw new org.springframework.security.access.AccessDeniedException(
                                "Aucun garage associé à ce compte Master.");
                    }
                }
            }
            if (garage == null && request.garageId() != null) {
                garage = garageRepository.findById(request.garageId())
                        .orElseThrow(() -> new IllegalArgumentException("Garage non trouvé"));
            }

            // Auto-generate matricule for Agent if not provided
            String agentMatricule = matricule;
            if (agentMatricule == null || agentMatricule.trim().isEmpty()) {
                agentMatricule = documentNumberGeneratorService.generateNextNumber(sn.oas.facturation.shared.documentNumber.DocumentType.AG);
            }

            user = Agent.builder()
                    .matricule(agentMatricule)
                    .phone(request.phone())
                    .username(request.username())
                    .firstName(request.firstName())
                    .lastName(request.lastName())
                    .email(request.email())
                    .password(passwordEncoder.encode(request.password()))
                    .type(request.type())
                    .role(request.role())
                    .garage(garage)
                    .build();
        } else if (request.type() == TypeUser.CLIENT) {
            user = Client.builder()
                    .matricule(matricule)
                    .phone(phone)
                    .username(request.username())
                    .firstName(request.firstName())
                    .lastName(request.lastName())
                    .email(email)
                    .password(passwordEncoder.encode(request.password()))
                    .type(request.type())
                    .typeClient(clientType)
                    .raisonSociale(clientType == TypeClient.ENTREPRISE ? request.raisonSociale().trim() : null)
                    .numeroEntreprise(clientType == TypeClient.ENTREPRISE ? request.numeroEntreprise().trim() : null)
                    .emailEntreprise(clientType == TypeClient.ENTREPRISE ? email : null)
                    .adresseEntreprise(clientType == TypeClient.ENTREPRISE ? request.adresseEntreprise().trim() : null)
                    .build();
        } else if (request.type() == TypeUser.TECHNICIEN) {
            // La création d’un compte interne relève du super-agent ou du Master de son garage.
            verifierCreateurTechnicienAutorise();

            Garage garage = garageContextResolver.resolveStaffRequest(request.garageId());

            // Auto-generate matricule for Technicien if not provided, en réutilisant la
            // numérotation DocumentType.MEC existante (pas de nouveau type de document).
            String technicienMatricule = matricule;
            if (technicienMatricule == null || technicienMatricule.trim().isEmpty()) {
                technicienMatricule = documentNumberGeneratorService.generateNextNumber(garage,
                        sn.oas.facturation.shared.documentNumber.DocumentType.MEC);
            }

            user = Technicien.builder()
                    .matricule(technicienMatricule)
                    .phone(request.phone())
                    .username(request.username())
                    .firstName(request.firstName())
                    .lastName(request.lastName())
                    .email(request.email())
                    .password(passwordEncoder.encode(request.password()))
                    .type(request.type())
                    .adresse(request.adresse())
                    .specialite(request.specialite())
                    .garage(garage)
                    .build();
        }
        else {
            throw new IllegalArgumentException("Type d'utilisateur non reconnu");
        }
        if (user instanceof Agent agent) {
            sn.oas.facturation.features.user.service.GarageAccess.update(agent, request.permissionOverrides());
        }
        userService.saveUser(user);
        
        if (email != null && !email.isEmpty()) {
            emailService.sendHtmlEmail(email, "Bienvenue chez Orient Auto Service",
                    clientEmailTemplateService.bienvenue(request.firstName()));
        }
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }

    private static void requireText(String value, String message) {
        if (!hasText(value)) throw new IllegalArgumentException(message);
    }

    private static final java.util.Set<Role> ROLES_AUTORISES_CREATION_TECHNICIEN =
            java.util.Set.of(Role.SUPER_AGENT, Role.MASTER);

    /**
     * Vérifie que la création d'un compte Technicien est bien à l'origine d'un Agent
     * authentifié avec le rôle SUPER_AGENT ou MASTER (un technicien ne peut pas se créer
     * lui-même, et le chef d'atelier n'est pas habilité à créer des comptes technicien).
     * Lève IllegalArgumentException sinon (traduit en 409 par GlobalExceptionHandler pour
     * /api/auth/signup, et en 400 par les contrôleurs staff qui catchent RuntimeException,
     * ex. TechnicienController).
     */
    private void verifierCreateurTechnicienAutorise() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        boolean autorise = auth != null && auth.isAuthenticated() && !auth.getName().equals("anonymousUser")
                && auth.getPrincipal() instanceof Agent agent
                && agent.getRole() != null
                && ROLES_AUTORISES_CREATION_TECHNICIEN.contains(agent.getRole());
        if (!autorise) {
            throw new IllegalArgumentException(
                    "La création d'un compte technicien nécessite d'être authentifié en tant que SUPER_AGENT ou MASTER");
        }
    }

    @Override
    public Agent getAgentConnecte() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        String username = auth.getName();
        User user = userRepository.findFirstByUsername(username)
                .or(() -> userRepository.findFirstByEmail(username))
                .orElseThrow(() -> new RuntimeException("Utilisateur connecté introuvable"));
        if (!(user instanceof Agent agent)) {
            throw new IllegalStateException("Cette opération requiert un compte Agent");
        }
        return agent;
    }
}
