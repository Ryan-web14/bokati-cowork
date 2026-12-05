package com.sni.bokaticowork.security.authentication.service.implementation;


import org.springframework.beans.factory.annotation.Autowired;
import com.sni.bokaticowork.core.settings.platform.PlatformSettings;
import com.sni.bokaticowork.core.audit.dto.response.UserSessionToken;
import com.sni.bokaticowork.core.audit.service.interfaces.UserSessionService;
import com.sni.bokaticowork.core.exception.customs.AccountLockedException;
import com.sni.bokaticowork.core.exception.customs.BadCredentialException;
import com.sni.bokaticowork.core.exception.customs.BadRequestException;
import com.sni.bokaticowork.core.exception.customs.ResourceNotFoundException;
import com.sni.bokaticowork.features.client.member.dto.request.CreateMemberRequest;
import com.sni.bokaticowork.security.admin.user.model.UserPrincipal;
import com.sni.bokaticowork.security.model.RefreshToken;
import com.sni.bokaticowork.security.admin.user.model.Users;
import com.sni.bokaticowork.security.admin.provisioning.service.interfaces.UserProvisioningService;
import com.sni.bokaticowork.security.admin.user.service.interfaces.UserService;
import com.sni.bokaticowork.security.authentication.dto.request.LoginRequest;
import com.sni.bokaticowork.security.authentication.dto.request.PasswordResetConfirmationRequest;
import com.sni.bokaticowork.security.authentication.dto.request.RefreshTokenRequest;
import com.sni.bokaticowork.security.authentication.dto.request.RegisterMemberRequest;
import com.sni.bokaticowork.security.authentication.dto.request.ValidateOttRequest;
import com.sni.bokaticowork.security.authentication.dto.response.CurrentUserResponse;
import com.sni.bokaticowork.security.authentication.dto.response.LoginResponse;
import com.sni.bokaticowork.security.authentication.dto.response.OttResponse;
import com.sni.bokaticowork.security.authentication.service.interfaces.AuthenticationService;
import com.sni.bokaticowork.security.authentication.service.interfaces.OneTimeTokenService;
import com.sni.bokaticowork.security.service.tokenService.implementation.JWTService;
import com.sni.bokaticowork.security.service.tokenService.interfaces.RefreshTokenService;
import com.sni.bokaticowork.security.service.passwordResetService.interfaces.PasswordResetService;
import com.sni.bokaticowork.security.service.user.CustomUserDetailService;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import io.jsonwebtoken.JwtException;
import java.time.Instant;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.LockedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@RequiredArgsConstructor
@Service
@Slf4j
public class   AuthenticationServiceImpl implements AuthenticationService {

    private static final String INVALID_CREDENTIALS_MESSAGE = "Invalid email or password";
    private final UserSessionService sessionService;
    private final AuthenticationManager authenticationManager;
    private final OneTimeTokenService oneTimeTokenService;
    private final UserProvisioningService userProvisioningService;
    private final UserService userService;
    private final CustomUserDetailService userDetailService;
    private final PasswordResetService passwordResetService;
    private final JWTService jwtService;
    private final RefreshTokenService refreshTokenService;
    private final com.sni.bokaticowork.security.registration.EmailDomainPolicy emailDomainPolicy;
    private final com.sni.bokaticowork.security.authentication.service.support.AccountMailGuard mailGuard;

    /** Reponse unique des routes qui envoient un code (05/12/2026) : rien ne dit si le compte existe. */
    static final String NEUTRAL_CODE_MESSAGE = "Si un compte existe pour cette adresse, un code vient d'y être envoyé.";

    private boolean staffAccount(String email) {
        try {
            return staffCodeLoginRefused(userDetailService.loadUserByUsername(email).getAuthorities());
        } catch (RuntimeException ex) {
            return false;
        }
    }

    /** Compte de l'adresse, ou nul (sans lever d'erreur : une adresse inconnue ne se revele pas). */
    private Users accountOrNull(String email) {
        if (email == null || !userService.userExists(email)) {
            return null;
        }
        try {
            return userService.getUserByEmailForService(email);
        } catch (ResourceNotFoundException ex) {
            return null;
        }
    }

    /**
     * Envoie un code au compte et rend le jeton de verification ; pour une adresse inconnue, ou une
     * demande trop proche de la precedente, rend un jeton de meme forme sans rien envoyer.
     */
    private OttResponse neutralCode(String email, String purpose) {
        Users user = accountOrNull(email);
        String token;
        if (user == null) {
            event(com.sni.bokaticowork.core.audit.security.SecurityEventType.UNKNOWN_ACCOUNT_REQUEST, null, email, "purpose", purpose);
            token = mailGuard.decoyVerificationToken(email);
        } else if ("LOGIN_CODE".equals(purpose) && staffAccount(email)) {
            // Compte de l'equipe : pas de code de connexion (reponse identique, rien ne se revele).
            event(com.sni.bokaticowork.core.audit.security.SecurityEventType.LOGIN_FAILURE, user, email,
                    "method", "ONE_TIME_CODE", "reason", "STAFF_CODE_LOGIN_DISABLED");
            token = mailGuard.verificationToken(user);
        } else if (mailGuard.codeRecentlySent(user)) {
            event(com.sni.bokaticowork.core.audit.security.SecurityEventType.ACCOUNT_MAIL_THROTTLED, user, email, "purpose", purpose);
            token = mailGuard.verificationToken(user);
        } else {
            token = oneTimeTokenService.generateOneTimeToken(user);
        }
        return OttResponse.builder().verificationToken(token).message(NEUTRAL_CODE_MESSAGE).build();
    }
    private com.sni.bokaticowork.core.audit.security.SecurityEvents securityEvents;

    /** Lot A2 : connexions, refus, deconnexions et alertes enregistres (facultatif dans les tests). */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    void setSecurityEvents(com.sni.bokaticowork.core.audit.security.SecurityEvents securityEvents) {
        this.securityEvents = securityEvents;
    }

    private void event(com.sni.bokaticowork.core.audit.security.SecurityEventType type, Users user, String login, Object... details) {
        if (securityEvents != null) {
            securityEvents.record(type, user == null ? null : user.getId(), user == null ? null : user.getUserId(), login, details);
        }
    }
    private final @org.springframework.context.annotation.Lazy com.sni.bokaticowork.features.subscription.promotion.pricing.referral.service.ReferralProgramService referralProgramService;
    private final @org.springframework.context.annotation.Lazy com.sni.bokaticowork.features.subscription.promotion.pricing.referral.service.ReferralService referralService;

    /**
     * Le delai pendant lequel un jeton tout juste consomme peut revenir sans alerte.
     *
     * <p>Deux onglets qui rafraichissent au meme instant presentent le meme jeton · le second
     * arrive apres la rotation. C'est un refus, pas un vol. Au-dela, un jeton consomme qui
     * revient signifie que deux personnes detiennent la meme valeur.</p>
     */
    @Value("${app.security.jwt.refresh-reuse-grace-seconds:30}")
    private long refreshReuseGraceSeconds;

    private PlatformSettings platformSettings;

    @Autowired(required = false)
    void setPlatformSettings(PlatformSettings platformSettings) {
        this.platformSettings = platformSettings;
    }

    private static final String REFRESH_REUSE_GRACE_KEY = "app.security.jwt.refresh-reuse-grace-seconds";

    private long refreshReuseGraceSeconds() {
        return platformSettings == null ? refreshReuseGraceSeconds
                : platformSettings.number(REFRESH_REUSE_GRACE_KEY, refreshReuseGraceSeconds);
    }

    /**
     * Lot A2 : un refus ne defait pas le compte des echecs ni le verrou decide juste avant. Sans le
     * {@code noRollbackFor}, l'exception qui repond 401 annulait l'increment : le verrouillage
     * apres trop d'echecs ne se declenchait jamais.
     */
    @Transactional(noRollbackFor = {BadCredentialException.class, AccountLockedException.class})
    public LoginResponse login(LoginRequest request, HttpServletRequest httpReq) throws AuthenticationException{

        log.debug("Authenticating user {}", request.getEmail());
            UsernamePasswordAuthenticationToken token = UsernamePasswordAuthenticationToken.unauthenticated(
                    request.getEmail(),request.getPassword());
            return authenticationAndCreateSesison(token, httpReq, "BACK_OFFICE".equalsIgnoreCase(
                    request.getSpace() == null ? null : request.getSpace().trim()));
    }

    /**
     * Connexion a l'espace d'administration (05/12/2026) : la seule qui donne un jeton d'equipe.
     * Un compte sans role d'equipe est refuse ; un jeton client n'ouvre jamais l'administration.
     */
    @Override
    @Transactional(noRollbackFor = {BadCredentialException.class, AccountLockedException.class})
    public LoginResponse loginBackOffice(LoginRequest request, HttpServletRequest httpReq) {
        UsernamePasswordAuthenticationToken token = UsernamePasswordAuthenticationToken.unauthenticated(
                request.getEmail(), request.getPassword());
        return authenticationAndCreateSesison(token, httpReq, true);
    }

    /**
     * Echange un jeton de rafraichissement contre une nouvelle paire.
     *
     * <p>Les refus ne defont pas ce qu'ils ont revoque · d'ou le {@code noRollbackFor}. Sans lui,
     * l'exception qui repond 401 annulait la fermeture des sessions decidee juste avant.</p>
     */
    @Transactional(noRollbackFor = BadCredentialException.class)
    public LoginResponse refreshToken(RefreshTokenRequest request, HttpServletRequest httpReq) {
        String oldRefreshToken = request.getRefreshToken();
        RefreshToken storedRefreshToken = refreshTokenService.findByToken(oldRefreshToken)
                .orElseThrow(() -> new BadCredentialException(INVALID_CREDENTIALS_MESSAGE));

        if (storedRefreshToken.isRevoked()) {
            handleConsumedRefreshToken(storedRefreshToken, httpReq);
            throw new BadCredentialException(INVALID_CREDENTIALS_MESSAGE);
        }

        Users staleUser = storedRefreshToken.getUser();
        String sessionId;
        try {
            if (storedRefreshToken.getExpiration() == null
                    || storedRefreshToken.getExpiration().isBefore(Instant.now())
                    || !jwtService.isTokenValid(oldRefreshToken, staleUser)) {
                throw new JwtException("Refresh token expired or not issued to this user");
            }
            sessionId = jwtService.extractSessionId(oldRefreshToken);
        } catch (JwtException ex) {
            refreshTokenService.revoke(storedRefreshToken);
            throw new BadCredentialException(INVALID_CREDENTIALS_MESSAGE);
        }

        // Une session fermee (deconnexion, administrateur, vol detecte) ne se rouvre pas par un
        // rafraichissement · c'etait le cas, refreshSession la remettait active.
        if (sessionService.isSessionRevoked(sessionId)) {
            refreshTokenService.revoke(storedRefreshToken);
            throw new BadCredentialException(INVALID_CREDENTIALS_MESSAGE);
        }

        // Reload user within this transaction so all lazy associations (roles, permissions)
        // are initialized before buildAccessToken creates a new UserPrincipal.
        // open-in-view=false means the session from getActiveToken() is already closed.
        UserPrincipal freshPrincipal;
        try {
            freshPrincipal = (UserPrincipal) userDetailService.loadUserByUsername(staleUser.getEmail());
        } catch (UsernameNotFoundException ex) {
            refreshTokenService.revoke(storedRefreshToken);
            throw new BadCredentialException(INVALID_CREDENTIALS_MESSAGE);
        }
        Users freshUser = freshPrincipal.getUser();
        if (!freshPrincipal.isEnabled()) {
            sessionService.revokeAllForUser(freshUser);
            throw new BadCredentialException(INVALID_CREDENTIALS_MESSAGE);
        }

        // Meme espace que la session (05/12/2026) : un jeton client ne devient jamais un jeton d'equipe.
        String newAccessToken = jwtService.generateAccessToken(freshUser, sessionId, sessionService.spaceOf(sessionId));
        String newRefreshToken = jwtService.generateRefreshToken(freshUser, sessionId);

        refreshTokenService.rotateToken(oldRefreshToken, newRefreshToken);
        sessionService.refreshSession(sessionId, newRefreshToken);

        return LoginResponse.builder()
                .accessToken(newAccessToken)
                .refreshToken(newRefreshToken)
                .build();
    }

    /**
     * Un jeton deja consomme revient · rafraichissement concurrent, ou vol.
     *
     * <p>Dans le delai de grace, c'est un second onglet · on refuse, sans plus. Au-dela, le jeton
     * a ete copie : le titulaire et un tiers detiennent la meme valeur, et on ne sait pas lequel
     * presente celle-ci. Toutes les sessions de l'utilisateur sont fermees, le voleur perd la
     * sienne, le titulaire se reconnecte. Un jeton revoque avant l'enregistrement de la date ne
     * declenche rien · on ne peut pas le dater.</p>
     */
    private void handleConsumedRefreshToken(RefreshToken stored, HttpServletRequest httpReq) {
        Instant revokedAt = stored.getRevokedAt();
        if (revokedAt == null) {
            return;
        }
        Users user = stored.getUser();
        if (revokedAt.isAfter(Instant.now().minusSeconds(refreshReuseGraceSeconds()))) {
            log.info("Jeton de rafraichissement presente apres sa rotation pour {} · rafraichissement concurrent, refuse",
                    user.getUserId());
            return;
        }
        log.warn("ALERTE SECURITE · jeton de rafraichissement deja consomme presente pour {} depuis {} "
                        + "(revoque le {}) · toutes ses sessions sont fermees",
                user.getUserId(), httpReq == null ? "?" : com.sni.bokaticowork.core.observability.RequestContext.clientIp(httpReq), revokedAt);
        sessionService.revokeAllForUser(user);
        event(com.sni.bokaticowork.core.audit.security.SecurityEventType.REFRESH_TOKEN_REUSE, user, user.getEmail(), "revokedAt", revokedAt.toString());
    }

    @Override
    public void logout(String token) {
        if (token == null || token.isBlank()) {
            return;
        }
        refreshTokenService.revokeToken(token);
        Authentication current = SecurityContextHolder.getContext().getAuthentication();
        if (current != null && current.getPrincipal() instanceof UserPrincipal principal) {
            event(com.sni.bokaticowork.core.audit.security.SecurityEventType.LOGOUT, principal.getUser(), principal.getUsername());
        }
        try {
            sessionService.invalidateSessionByToken(token);
        } catch (ResourceNotFoundException ignored) {
            log.debug("No session found for logout token");
        }
    }

    @Override
    public OttResponse ottLogin(String email) {
        // Avant le 05/12/2026 : 404 pour une adresse inconnue, ce qui revelait les comptes.
        return neutralCode(email, "LOGIN_CODE");
    }

    @Override
    @Transactional
    public LoginResponse validateOttLogin(ValidateOttRequest ottRequest, HttpServletRequest request) {

        // Un code faux ou echu ne porte pas de cle true · get(true) rendait null, puis
        // email.isEmpty() levait une NullPointerException et la reponse etait un 500.
        String email;
        try {
            email = oneTimeTokenService.validateOneTimeToken(ottRequest.getOttToken(), ottRequest.getVerificationToken()).get(true);
        } catch (JwtException e) {
            event(com.sni.bokaticowork.core.audit.security.SecurityEventType.LOGIN_FAILURE, null, null, "method", "ONE_TIME_CODE", "reason", "INVALID_TOKEN");
            throw new BadCredentialException("Invalid token");
        }

        if(email == null || email.isEmpty()){
            event(com.sni.bokaticowork.core.audit.security.SecurityEventType.LOGIN_FAILURE, null, null, "method", "ONE_TIME_CODE", "reason", "INVALID_CODE");
            throw new BadCredentialException("Invalid token");
        }

        // Memes refus que la connexion par mot de passe, et avant la verification du portail :
        // celle-ci reactive et deverrouille le compte d'un membre non actif, elle ne doit pas
        // rouvrir un compte verrouille ou desactive.
        UserPrincipal principal;
        try {
            principal = (UserPrincipal) userDetailService.loadUserByUsername(email);
        } catch (UsernameNotFoundException e) {
            throw new BadCredentialException(INVALID_CREDENTIALS_MESSAGE);
        }
        try {
            assertAccountUsable(principal);
        } catch (AccountLockedException locked) {
            event(com.sni.bokaticowork.core.audit.security.SecurityEventType.LOGIN_REFUSED_LOCKED, principal.getUser(), email, "method", "ONE_TIME_CODE");
            throw locked;
        }
        if (staffCodeLoginRefused(principal.getAuthorities())) {
            event(com.sni.bokaticowork.core.audit.security.SecurityEventType.LOGIN_FAILURE, principal.getUser(), email,
                    "method", "ONE_TIME_CODE", "reason", "STAFF_CODE_LOGIN_DISABLED");
            throw new BadCredentialException("La connexion par code n'est pas ouverte aux comptes de l'équipe : connectez-vous avec votre mot de passe.");
        }

        userProvisioningService.completePortalVerification(email, "OTT_VERIFICATION");
        principal = (UserPrincipal) userDetailService.loadUserByUsername(email);

        return authenticationAndCreateSesison(principal, request);
    }

    /**
     * Les controles d'etat du compte que le fournisseur d'authentification applique a la
     * connexion par mot de passe · verrou d'abord, puis desactivation et expiration.
     */
    private void assertAccountUsable(UserPrincipal principal) {
        if (!principal.isAccountNonLocked()) {
            log.warn("Login attempt on locked account: {}", principal.getUsername());
            throw new AccountLockedException("Your account is locked. Use the unlock-account flow to regain access.");
        }
        if (!principal.isEnabled() || !principal.isAccountNonExpired() || !principal.isCredentialsNonExpired()) {
            log.warn("Login attempt on disabled or expired account: {}", principal.getUsername());
            throw new BadCredentialException(INVALID_CREDENTIALS_MESSAGE);
        }
    }

    @Override
    public void resetPassword(String email) {
        // Reponse identique pour toute adresse (05/12/2026) : avant, 404 pour une adresse inconnue.
        // Un meme compte recoit au plus un lien par delai de garde (harcelement par courriel).
        Users user = accountOrNull(email);
        if (user == null) {
            event(com.sni.bokaticowork.core.audit.security.SecurityEventType.UNKNOWN_ACCOUNT_REQUEST, null, email, "purpose", "PASSWORD_RESET");
            return;
        }
        if (mailGuard.resetRecentlySent(user)) {
            event(com.sni.bokaticowork.core.audit.security.SecurityEventType.ACCOUNT_MAIL_THROTTLED, user, email, "purpose", "PASSWORD_RESET");
            return;
        }
        passwordResetService.generatePasswordResetToken(user);
        event(com.sni.bokaticowork.core.audit.security.SecurityEventType.PASSWORD_RESET_REQUESTED, user, email);
    }

    @Override
    public void validateResetPassword(PasswordResetConfirmationRequest request) {
        passwordResetService.validatePasswordResetToken(request.getToken(), request.getNewPassword());
    }

    @Override
    public CurrentUserResponse currentUser(Authentication authentication) {
        if (authentication == null || !(authentication.getPrincipal() instanceof UserPrincipal principal)) {
            throw new BadCredentialException("User is not authenticated");
        }
        return CurrentUserResponse.builder()
                .userId(principal.getUser().getUserId())
                .email(principal.getUser().getEmail())
                .accountEnabled(Boolean.TRUE.equals(principal.getUser().getIsAccountEnabled()))
                .authorities(principal.getAuthorities().stream().map(Object::toString).sorted().toList())
                .build();
    }


    @Override
    @Transactional
    public OttResponse register(RegisterMemberRequest request) {
        // Avant toute ecriture · une adresse reservee ou jetable ne recevra jamais le code de
        // verification, et le compte resterait la, inutile.
        emailDomainPolicy.assertAcceptable(request.getEmail());
        String referralCode = org.springframework.util.StringUtils.hasText(request.getReferralCode())
                ? request.getReferralCode().trim() : null;
        if (referralCode != null) {
            referralProgramService.requireUsableCode(referralCode);
        }
        CreateMemberRequest createReq = CreateMemberRequest.builder()
                .firstname(request.getFirstname())
                .lastname(request.getLastname())
                .email(request.getEmail())
                .password(request.getPassword())
                .phone(request.getPhone())
                .phoneCountry(request.getPhoneCountry())
                .whatsappPhone(request.getWhatsappPhone())
                .customerType("PERSON")
                .address(request.getAddress())
                .birthDate(request.getBirthDate())
                .gender(request.getGender())
                .preferredCommunicationChannel(request.getPreferredCommunicationChannel())
                .generatePassword(false)
                .build();
        var member = userProvisioningService.registerMemberFromPortal(createReq);
        if (referralCode != null) {
            // Le filleul est enregistre ; la recompense attend la regle du programme (premier
            // paiement par defaut), rien n'est accorde ici
            referralService.register(referralCode, "MEMBER", member.getMemberId());
        }
        Users user = userService.getUserByEmailForService(request.getEmail());
        String verificationToken = oneTimeTokenService.generateOneTimeToken(user);
        return OttResponse.builder()
                .verificationToken(verificationToken)
                .message("Registration successful. Please verify your email with the code sent to " + request.getEmail())
                .build();
    }

    @Override
    public OttResponse requestUnlockAccount(String email) {
        // Avant le 05/12/2026 : jeton nul pour une adresse inconnue, rempli sinon.
        return neutralCode(email, "UNLOCK");
    }

    @Override
    @Transactional
    public void confirmUnlockAccount(ValidateOttRequest request) {
        Map<Boolean, String> result = oneTimeTokenService.validateOneTimeToken(request.getOttToken(), request.getVerificationToken());
        String email = result.get(true);
        if (email == null || email.isEmpty()) {
            throw new BadCredentialException("Invalid or expired unlock code");
        }
        userService.unlockAccount(email);
    }

    @Override
    public OttResponse resendEmailVerification(String email) {
        return neutralCode(email, "EMAIL_VERIFICATION");
    }

    /**
     * Authenticates a user using the provided authentication token and establishes a new session, use for normal login(email, password)
     *
     * @param token the authentication token containing the user's credentials
     * @param request the HTTP servlet request associated with the current session
     * @return a {@code LoginResponse} object containing the new access token and refresh token
     * @throws BadCredentialException if the authentication process fails due to invalid credentials
     */
    private LoginResponse authenticationAndCreateSesison(UsernamePasswordAuthenticationToken token, HttpServletRequest request){
        return authenticationAndCreateSesison(token, request, false);
    }

    /**
     * {@code backOffice} : l'espace d'administration est demande. Un compte sans role d'equipe
     * (membre, client) est refuse apres la verification du mot de passe et avant toute ecriture :
     * ni session ouverte, ni ancienne session fermee, ni echec de connexion compte.
     */
    private LoginResponse authenticationAndCreateSesison(UsernamePasswordAuthenticationToken token, HttpServletRequest request, boolean backOffice){
        try{
            Authentication authentication = authenticationManager.authenticate(token);
            UserPrincipal principal = (UserPrincipal) authentication.getPrincipal();
            if (backOffice && !com.sni.bokaticowork.security.authorization.SecurityRoles.hasAdminRealmRole(principal.getAuthorities())) {
                log.warn("Back-office login refused for an account without staff role: {}", principal.getUsername());
                event(com.sni.bokaticowork.core.audit.security.SecurityEventType.LOGIN_REFUSED_BACK_OFFICE, principal.getUser(), principal.getUsername());
                SecurityContextHolder.clearContext();
                throw new com.sni.bokaticowork.core.exception.customs.BackOfficeAccessDeniedException(
                        "Ce compte n'a pas accès à l'espace d'administration");
            }
            SecurityContextHolder.getContext().setAuthentication(authentication);
            sessionService.invalidateOldestSessionByUser(principal.getUser());
            return createSessionAndResponse(request, principal, "PASSWORD", backOffice
                    ? com.sni.bokaticowork.security.service.tokenService.implementation.JWTService.SPACE_STAFF
                    : com.sni.bokaticowork.security.service.tokenService.implementation.JWTService.SPACE_CLIENT);
        } catch (LockedException e) {
            log.warn("Login attempt on locked account: {}", token.getPrincipal());
            event(com.sni.bokaticowork.core.audit.security.SecurityEventType.LOGIN_REFUSED_LOCKED, null, String.valueOf(token.getPrincipal()), "method", "PASSWORD");
            throw new AccountLockedException("Your account is locked. Use the unlock-account flow to regain access.");
        } catch (AuthenticationException e){
            Object principal = token.getPrincipal();
            if (principal instanceof String email) {
                userService.recordLoginFailure(email);
                event(com.sni.bokaticowork.core.audit.security.SecurityEventType.LOGIN_FAILURE, null, email, "method", "PASSWORD", "reason", e.getClass().getSimpleName());
            }
            log.warn("Error authenticating user", e);
            throw new BadCredentialException(INVALID_CREDENTIALS_MESSAGE);
        }
    }

    /**
     * Authenticates a user based on the provided {@code UserPrincipal} and creates a new session , use for ott
     *
     * @param principal the authenticated user principal containing user details and authorities
     * @param request the HTTP servlet request associated with the current session
     * @return a {@code LoginResponse} object containing the generated access token and refresh token
     */
    private LoginResponse authenticationAndCreateSesison(UserPrincipal principal, HttpServletRequest request){
        UsernamePasswordAuthenticationToken authToken = new UsernamePasswordAuthenticationToken(
                principal,
                null,
                principal.getAuthorities()
        );

        authToken.setDetails((new WebAuthenticationDetailsSource().buildDetails(request)));
        SecurityContextHolder.getContext().setAuthentication(authToken);

        return createSessionAndResponse(request, principal, "ONE_TIME_CODE",
                com.sni.bokaticowork.security.service.tokenService.implementation.JWTService.SPACE_CLIENT);
    }

    private com.sni.bokaticowork.security.authentication.service.support.NewLoginNotifier newLoginNotifier;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    void setNewLoginNotifier(com.sni.bokaticowork.security.authentication.service.support.NewLoginNotifier newLoginNotifier) {
        this.newLoginNotifier = newLoginNotifier;
    }

    /**
     * Connexion par code pour un compte de l'equipe (05/12/2026) : fermee par defaut, parametre
     * {@code app.security.staff.code-login-enabled}. Un code recu par courriel ne suffit pas a ouvrir
     * le back-office : la boite mail d'un membre de l'equipe ne doit pas valoir sa session.
     */
    private boolean staffCodeLoginRefused(java.util.Collection<? extends org.springframework.security.core.GrantedAuthority> authorities) {
        boolean enabled = platformSettings != null && platformSettings.bool("app.security.staff.code-login-enabled", false);
        return !enabled && com.sni.bokaticowork.security.authorization.SecurityRoles.hasAdminRealmRole(authorities);
    }

    private LoginResponse createSessionAndResponse(HttpServletRequest request, UserPrincipal principal, String method, String space) {
        UserSessionToken tokens = sessionService.createSession(request, principal, space);
        userService.recordLoginSuccess(principal.getUser().getEmail());
        event(com.sni.bokaticowork.core.audit.security.SecurityEventType.LOGIN_SUCCESS, principal.getUser(), principal.getUsername(), "method", method);
        if (newLoginNotifier != null) {
            newLoginNotifier.afterLogin(principal.getUser(), com.sni.bokaticowork.core.observability.RequestContext.clientIp(request),
                    request == null ? null : request.getHeader("User-Agent"), method);
        }

        String setupUrl = null;
        if (superAdminInvitations != null) {
            try {
                setupUrl = superAdminInvitations.issueOnLogin(principal.getUser()).orElse(null);
            } catch (RuntimeException ex) {
                log.warn("Invitation super-administrateur non emise : {}", ex.getMessage());
            }
        }
        return LoginResponse.builder()
                .accessToken(tokens.getAccessToken())
                .refreshToken(tokens.getRefreshToken())
                .emailVerified(principal.getUser().emailVerified())
                .space(space)
                .passwordChangeRequired(Boolean.TRUE.equals(principal.getUser().getMustChangePassword()))
                .roles(principal.getAuthorities().stream().map(Object::toString).sorted().toList())
                .superAdminSetupUrl(setupUrl)
                .redirectUrl(setupUrl)
                .build();
    }

    private com.sni.bokaticowork.security.superadmin.SuperAdminInvitationService superAdminInvitations;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    void setSuperAdminInvitations(@org.springframework.context.annotation.Lazy com.sni.bokaticowork.security.superadmin.SuperAdminInvitationService superAdminInvitations) {
        this.superAdminInvitations = superAdminInvitations;
    }

}
