package com.sni.bokaticowork.security.threat;

import com.sni.bokaticowork.core.audit.aop.Audited;
import com.sni.bokaticowork.core.audit.security.SecurityEventRepository;
import com.sni.bokaticowork.core.utils.path.ApiPath;
import com.sni.bokaticowork.security.ratelimit.ClientIpResolver;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.List;

/**
 * Securite des adresses IP (lot S4a) : etat de la detection, adresses suspectes, liste noire,
 * liste blanche. Lecture : droit {@code SECURITY:READ} ; ecriture : {@code SECURITY:MANAGE}
 * ({@code AdminApiAuthorizationManager}, chemin {@code /admin/security}).
 */
@RestController
@RequestMapping(ApiPath.V1 + "/admin/security/ip")
@RequiredArgsConstructor
public class IpSecurityController {

    private final IpBlockService blocks;
    private final ThreatDetector detector;
    private final ClientIpResolver clientIpResolver;
    private final SecurityEventRepository events;

    /** Etat de la protection. {@code yourIp} : l'adresse vue par le serveur pour cette requete. */
    public record Status(String mode, int threshold, long windowMinutes, int distinctAccounts, List<Integer> durationsMinutes,
                         int activeBlocks, int allowListSize, String yourIp, boolean yourIpAllowed) {
    }

    public record BlockView(Long id, String address, String source, String reason, Integer score, Integer offenseRank, Instant createdAt,
                            String createdBy, Instant expiresAt, Instant liftedAt, String liftedBy, String liftReason, long hitCount,
                            Instant lastHitAt, boolean active) {
        static BlockView of(IpBlock block) {
            return new BlockView(block.getId(), block.getAddress(), block.getSource(), block.getReason(), block.getScore(),
                    block.getOffenseRank(), block.getCreatedAt(), block.getCreatedBy(), block.getExpiresAt(), block.getLiftedAt(),
                    block.getLiftedBy(), block.getLiftReason(), block.getHitCount() == null ? 0 : block.getHitCount(),
                    block.getLastHitAt(), block.activeAt(Instant.now()));
        }
    }

    public record AllowView(Long id, String address, String label, Instant createdAt, String createdBy) {
        static AllowView of(IpAllow allow) {
            return new AllowView(allow.getId(), allow.getAddress(), allow.getLabel(), allow.getCreatedAt(), allow.getCreatedBy());
        }
    }

    public record EventView(Instant at, String type, String login, String path, String details) {
    }

    public record AddressView(ThreatDetector.Score score, List<BlockView> blocks, List<EventView> recentEvents) {
    }

    /** {@code minutes} vide ou 0 : jusqu'a levee manuelle. */
    public record BlockRequest(String address, Integer minutes, String reason) {
    }

    public record LiftRequest(String reason) {
    }

    public record AllowRequest(String address, String label) {
    }

    @GetMapping("/status")
    public ResponseEntity<Status> status(HttpServletRequest request) {
        String ip = clientIpResolver.resolve(request);
        return ResponseEntity.ok(new Status(detector.mode(), detector.threshold(), detector.window().toMinutes(), detector.distinctAccounts(),
                detector.durations(), blocks.history(true, 0, 0).size(), blocks.allowList().size(), ip, blocks.isAllowed(ip)));
    }

    /** Adresses qui ont un score en ce moment, les plus hautes d'abord. */
    @GetMapping("/suspects")
    public ResponseEntity<List<ThreatDetector.Score>> suspects(@RequestParam(defaultValue = "50") int limit) {
        return ResponseEntity.ok(detector.suspects(Math.min(500, limit)));
    }

    /** Une adresse : score, blocages, evenements des dernieres 24 heures. */
    @GetMapping("/addresses/{ip}")
    public ResponseEntity<AddressView> address(@PathVariable String ip) {
        String normalized = IpBlockService.normalize(ip);
        List<EventView> recent = events.findByIpAddressAndCreatedAtAfterOrderByCreatedAtDesc(normalized,
                        Instant.now().minusSeconds(86_400), org.springframework.data.domain.PageRequest.of(0, 200)).stream()
                .map(event -> new EventView(event.getCreatedAt(), event.getEventType(), event.getLogin(), event.getPath(),
                        event.getDetailsJson()))
                .toList();
        return ResponseEntity.ok(new AddressView(detector.score(normalized),
                blocks.historyOf(normalized).stream().map(BlockView::of).toList(), recent));
    }

    /** {@code status} : ACTIVE (defaut, blocages en vigueur) ou ALL (historique, page par page). */
    @GetMapping("/blocks")
    public ResponseEntity<List<BlockView>> blocks(@RequestParam(defaultValue = "ACTIVE") String status,
                                                  @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "50") int size) {
        return ResponseEntity.ok(blocks.history(!"ALL".equalsIgnoreCase(status), page, size).stream().map(BlockView::of).toList());
    }

    @PostMapping("/blocks")
    @Audited(module = "SECURITY", action = "IP_BLOCK", ressource = "security_ip_block")
    public ResponseEntity<BlockView> block(@RequestBody BlockRequest request) {
        return ResponseEntity.status(201).body(BlockView.of(blocks.manualBlock(request.address(), request.minutes(), request.reason(), actor())));
    }

    @PostMapping("/blocks/{id}/lift")
    @Audited(module = "SECURITY", action = "IP_UNBLOCK", ressource = "security_ip_block")
    public ResponseEntity<BlockView> lift(@PathVariable Long id, @RequestBody(required = false) LiftRequest request) {
        return ResponseEntity.ok(BlockView.of(blocks.lift(id, request == null ? null : request.reason(), actor())));
    }

    @GetMapping("/allowlist")
    public ResponseEntity<List<AllowView>> allowList() {
        return ResponseEntity.ok(blocks.allowList().stream().map(AllowView::of).toList());
    }

    @PostMapping("/allowlist")
    @Audited(module = "SECURITY", action = "IP_ALLOW", ressource = "security_ip_allow")
    public ResponseEntity<AllowView> allow(@RequestBody AllowRequest request) {
        return ResponseEntity.status(201).body(AllowView.of(blocks.allow(request.address(), request.label(), actor())));
    }

    @DeleteMapping("/allowlist/{id}")
    @Audited(module = "SECURITY", action = "IP_DISALLOW", ressource = "security_ip_allow")
    public ResponseEntity<Void> disallow(@PathVariable Long id) {
        blocks.disallow(id);
        return ResponseEntity.noContent().build();
    }

    private static String actor() {
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        return authentication == null ? "SYSTEM" : authentication.getName();
    }
}
