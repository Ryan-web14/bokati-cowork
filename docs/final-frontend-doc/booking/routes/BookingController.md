# BookingController

> Fichier généré par `tools/frontend-doc` depuis le code. Ne pas le modifier à la main : relancer la génération.

Module [booking](../README.md) · 49 route(s).

## Routes

<a id="r-get-sni-api-v1-bookings"></a>
### GET /sni/api/v1/bookings

- Accès : back-office : rôle d'administration et droit `BOOKING:READ`
- Réponse : `PaginatedResponse<BookingResponse>`
- Modèles : [PaginatedResponse](#m-PaginatedResponse), [BookingResponse](#m-BookingResponse), [SubscriberType](#m-SubscriberType), [BookingStatus](#m-BookingStatus)
- Code : `src/main/java/com/sni/bokaticowork/features/booking/controller/BookingController.java`, méthode `list`

| Paramètre | Où | Type | Requis | Défaut |
| --- | --- | --- | --- | --- |
| `query` | requête | `String` |  |  |
| `ownerType` | requête | `SubscriberType` |  |  |
| `ownerCode` | requête | `String` |  |  |
| `resourceCode` | requête | `String` |  |  |
| `status` | requête | `BookingStatus` |  |  |
| `startedFrom` | requête | `LocalDateTime` |  |  |
| `startedTo` | requête | `LocalDateTime` |  |  |
| `page, size, sort` | requête (pagination) | `Pageable` |  | size=20 |

<a id="r-post-sni-api-v1-bookings"></a>
### POST /sni/api/v1/bookings

- Accès : back-office : rôle d'administration et droit `BOOKING:CREATE`
- Corps JSON (obligatoire) : `CreateBookingRequest`
- Réponse : `BookingResponse`
- Modèles : [BookingResponse](#m-BookingResponse), [CreateBookingRequest](#m-CreateBookingRequest)
- Code : `src/main/java/com/sni/bokaticowork/features/booking/controller/BookingController.java`, méthode `create`

<a id="r-get-sni-api-v1-bookings-batches"></a>
### GET /sni/api/v1/bookings/batches

- Accès : back-office : rôle d'administration et droit `BOOKING:READ`
- Réponse : `PaginatedResponse<BookingBatchResponse.Summary>`
- Modèles : [PaginatedResponse](#m-PaginatedResponse), [BookingBatchResponse.Summary](#m-BookingBatchResponse-Summary)
- Code : `src/main/java/com/sni/bokaticowork/features/booking/controller/BookingController.java`, méthode `listBatches`

| Paramètre | Où | Type | Requis | Défaut |
| --- | --- | --- | --- | --- |
| `page` | requête | `int` |  | 0 |
| `size` | requête | `int` |  | 20 |

<a id="r-post-sni-api-v1-bookings-batches"></a>
### POST /sni/api/v1/bookings/batches

- Accès : back-office : rôle d'administration et droit `BOOKING:CREATE`
- Corps JSON (obligatoire) : `CreateBookingBatchRequest`
- Réponse : `BookingBatchResponse`
- Modèles : [BookingBatchResponse](#m-BookingBatchResponse), [CreateBookingBatchRequest](#m-CreateBookingBatchRequest)
- Code : `src/main/java/com/sni/bokaticowork/features/booking/controller/BookingController.java`, méthode `createBatch`

<a id="r-get-sni-api-v1-bookings-batches-batchnumber"></a>
### GET /sni/api/v1/bookings/batches/{batchNumber}

- Accès : back-office : rôle d'administration et droit `BOOKING:READ`
- Réponse : `BookingBatchResponse`
- Modèles : [BookingBatchResponse](#m-BookingBatchResponse)
- Code : `src/main/java/com/sni/bokaticowork/features/booking/controller/BookingController.java`, méthode `getBatch`

| Paramètre | Où | Type | Requis | Défaut |
| --- | --- | --- | --- | --- |
| `batchNumber` | chemin | `String` | oui |  |

<a id="r-get-sni-api-v1-bookings-cancellation-policy"></a>
### GET /sni/api/v1/bookings/cancellation-policy

- Accès : back-office : rôle d'administration et droit `BOOKING:READ`
- Réponse : `List<CancellationPolicyResponse>`
- Modèles : [CancellationPolicyResponse](#m-CancellationPolicyResponse)
- Code : `src/main/java/com/sni/bokaticowork/features/booking/controller/BookingController.java`, méthode `cancellationPolicy`

<a id="r-post-sni-api-v1-bookings-check-availability"></a>
### POST /sni/api/v1/bookings/check-availability

- Accès : back-office : rôle d'administration et droit `BOOKING:CREATE`
- Corps JSON (obligatoire) : `BookingAvailabilityRequest`
- Réponse : `BookingAvailabilityResponse`
- Modèles : [BookingAvailabilityResponse](#m-BookingAvailabilityResponse), [BookingAvailabilityRequest](#m-BookingAvailabilityRequest)
- Code : `src/main/java/com/sni/bokaticowork/features/booking/controller/BookingController.java`, méthode `checkAvailability`

<a id="r-patch-sni-api-v1-bookings-check-in-qr-checkintoken"></a>
### PATCH /sni/api/v1/bookings/check-in/qr/{checkInToken}

- Accès : back-office : rôle d'administration et droit `BOOKING:CHECKIN`
- Corps JSON (facultatif) : `BookingCheckRequest`
- Réponse : `BookingResponse`
- Modèles : [BookingResponse](#m-BookingResponse), [BookingCheckRequest](#m-BookingCheckRequest)
- Code : `src/main/java/com/sni/bokaticowork/features/booking/controller/BookingController.java`, méthode `checkInByToken`

| Paramètre | Où | Type | Requis | Défaut |
| --- | --- | --- | --- | --- |
| `checkInToken` | chemin | `String` | oui |  |

<a id="r-post-sni-api-v1-bookings-holds"></a>
### POST /sni/api/v1/bookings/holds

- Accès : back-office : rôle d'administration et droit `BOOKING:CREATE`
- Corps JSON (obligatoire) : `CreateBookingHoldRequest`
- Réponse : `BookingHoldResponse`
- Modèles : [BookingHoldResponse](#m-BookingHoldResponse), [CreateBookingHoldRequest](#m-CreateBookingHoldRequest)
- Code : `src/main/java/com/sni/bokaticowork/features/booking/controller/BookingController.java`, méthode `createHold`

<a id="r-post-sni-api-v1-bookings-holds-expire-due"></a>
### POST /sni/api/v1/bookings/holds/expire-due

- Accès : back-office : rôle d'administration et droit `BOOKING:CREATE`
- Réponse : `Integer`
- Code : `src/main/java/com/sni/bokaticowork/features/booking/controller/BookingController.java`, méthode `expireHolds`

| Paramètre | Où | Type | Requis | Défaut |
| --- | --- | --- | --- | --- |
| `limit` | requête | `int` |  | 100 |

<a id="r-patch-sni-api-v1-bookings-holds-holdnumber-release"></a>
### PATCH /sni/api/v1/bookings/holds/{holdNumber}/release

- Accès : back-office : rôle d'administration et droit `BOOKING:UPDATE`
- Réponse : `BookingHoldResponse`
- Modèles : [BookingHoldResponse](#m-BookingHoldResponse)
- Code : `src/main/java/com/sni/bokaticowork/features/booking/controller/BookingController.java`, méthode `releaseHold`

| Paramètre | Où | Type | Requis | Défaut |
| --- | --- | --- | --- | --- |
| `holdNumber` | chemin | `String` | oui |  |

<a id="r-get-sni-api-v1-bookings-metrics-overview"></a>
### GET /sni/api/v1/bookings/metrics/overview

- Accès : back-office : rôle d'administration et droit `BOOKING:READ`
- Réponse : `BookingMetricsOverviewResponse`
- Modèles : [BookingMetricsOverviewResponse](#m-BookingMetricsOverviewResponse)
- Code : `src/main/java/com/sni/bokaticowork/features/booking/controller/BookingController.java`, méthode `metrics`

<a id="r-post-sni-api-v1-bookings-notifications-dispatch-due"></a>
### POST /sni/api/v1/bookings/notifications/dispatch-due

- Accès : back-office : rôle d'administration et droit `BOOKING:CREATE`
- Réponse : `Integer`
- Code : `src/main/java/com/sni/bokaticowork/features/booking/controller/BookingController.java`, méthode `dispatchDueNotifications`

| Paramètre | Où | Type | Requis | Défaut |
| --- | --- | --- | --- | --- |
| `limit` | requête | `int` |  | 100 |

<a id="r-get-sni-api-v1-bookings-policies"></a>
### GET /sni/api/v1/bookings/policies

- Accès : back-office : rôle d'administration et droit `BOOKING:READ`
- Réponse : `List<BookingAudiencePolicyResponse>`
- Modèles : [BookingAudiencePolicyResponse](#m-BookingAudiencePolicyResponse)
- Code : `src/main/java/com/sni/bokaticowork/features/booking/controller/BookingController.java`, méthode `listPolicies`

| Paramètre | Où | Type | Requis | Défaut |
| --- | --- | --- | --- | --- |
| `active` | requête | `Boolean` |  |  |

<a id="r-post-sni-api-v1-bookings-policies"></a>
### POST /sni/api/v1/bookings/policies

- Accès : back-office : rôle d'administration et droit `BOOKING:CREATE`
- Corps JSON (obligatoire) : `CreateBookingAudiencePolicyRequest`
- Réponse : `BookingAudiencePolicyResponse`
- Modèles : [BookingAudiencePolicyResponse](#m-BookingAudiencePolicyResponse), [CreateBookingAudiencePolicyRequest](#m-CreateBookingAudiencePolicyRequest)
- Code : `src/main/java/com/sni/bokaticowork/features/booking/controller/BookingController.java`, méthode `createPolicy`

<a id="r-put-sni-api-v1-bookings-policies-policynumber"></a>
### PUT /sni/api/v1/bookings/policies/{policyNumber}

- Accès : back-office : rôle d'administration et droit `BOOKING:UPDATE`
- Corps JSON (obligatoire) : `CreateBookingAudiencePolicyRequest`
- Réponse : `BookingAudiencePolicyResponse`
- Modèles : [BookingAudiencePolicyResponse](#m-BookingAudiencePolicyResponse), [CreateBookingAudiencePolicyRequest](#m-CreateBookingAudiencePolicyRequest)
- Code : `src/main/java/com/sni/bokaticowork/features/booking/controller/BookingController.java`, méthode `updatePolicy`

| Paramètre | Où | Type | Requis | Défaut |
| --- | --- | --- | --- | --- |
| `policyNumber` | chemin | `String` | oui |  |

<a id="r-patch-sni-api-v1-bookings-policies-policynumber-activate"></a>
### PATCH /sni/api/v1/bookings/policies/{policyNumber}/activate

- Accès : back-office : rôle d'administration et droit `BOOKING:UPDATE`
- Réponse : `BookingAudiencePolicyResponse`
- Modèles : [BookingAudiencePolicyResponse](#m-BookingAudiencePolicyResponse)
- Code : `src/main/java/com/sni/bokaticowork/features/booking/controller/BookingController.java`, méthode `activatePolicy`

| Paramètre | Où | Type | Requis | Défaut |
| --- | --- | --- | --- | --- |
| `policyNumber` | chemin | `String` | oui |  |

<a id="r-patch-sni-api-v1-bookings-policies-policynumber-deactivate"></a>
### PATCH /sni/api/v1/bookings/policies/{policyNumber}/deactivate

- Accès : back-office : rôle d'administration et droit `BOOKING:UPDATE`
- Réponse : `BookingAudiencePolicyResponse`
- Modèles : [BookingAudiencePolicyResponse](#m-BookingAudiencePolicyResponse)
- Code : `src/main/java/com/sni/bokaticowork/features/booking/controller/BookingController.java`, méthode `deactivatePolicy`

| Paramètre | Où | Type | Requis | Défaut |
| --- | --- | --- | --- | --- |
| `policyNumber` | chemin | `String` | oui |  |

<a id="r-get-sni-api-v1-bookings-quota-overrides"></a>
### GET /sni/api/v1/bookings/quota-overrides

- Accès : back-office : rôle d'administration et droit `BOOKING:READ`
- Réponse : `List<BookingQuotaOverrideResponse>`
- Modèles : [BookingQuotaOverrideResponse](#m-BookingQuotaOverrideResponse)
- Code : `src/main/java/com/sni/bokaticowork/features/booking/controller/BookingController.java`, méthode `listQuotaOverrides`

| Paramètre | Où | Type | Requis | Défaut |
| --- | --- | --- | --- | --- |
| `active` | requête | `Boolean` |  |  |

<a id="r-post-sni-api-v1-bookings-quota-overrides"></a>
### POST /sni/api/v1/bookings/quota-overrides

- Accès : back-office : rôle d'administration et droit `BOOKING:CREATE`
- Corps JSON (obligatoire) : `CreateBookingQuotaOverrideRequest`
- Réponse : `BookingQuotaOverrideResponse`
- Modèles : [BookingQuotaOverrideResponse](#m-BookingQuotaOverrideResponse), [CreateBookingQuotaOverrideRequest](#m-CreateBookingQuotaOverrideRequest)
- Code : `src/main/java/com/sni/bokaticowork/features/booking/controller/BookingController.java`, méthode `createQuotaOverride`

<a id="r-put-sni-api-v1-bookings-quota-overrides-overridenumber"></a>
### PUT /sni/api/v1/bookings/quota-overrides/{overrideNumber}

- Accès : back-office : rôle d'administration et droit `BOOKING:UPDATE`
- Corps JSON (obligatoire) : `UpdateBookingQuotaOverrideRequest`
- Réponse : `BookingQuotaOverrideResponse`
- Modèles : [BookingQuotaOverrideResponse](#m-BookingQuotaOverrideResponse), [UpdateBookingQuotaOverrideRequest](#m-UpdateBookingQuotaOverrideRequest)
- Code : `src/main/java/com/sni/bokaticowork/features/booking/controller/BookingController.java`, méthode `updateQuotaOverride`

| Paramètre | Où | Type | Requis | Défaut |
| --- | --- | --- | --- | --- |
| `overrideNumber` | chemin | `String` | oui |  |

<a id="r-patch-sni-api-v1-bookings-quota-overrides-overridenumber-activate"></a>
### PATCH /sni/api/v1/bookings/quota-overrides/{overrideNumber}/activate

- Accès : back-office : rôle d'administration et droit `BOOKING:UPDATE`
- Réponse : `BookingQuotaOverrideResponse`
- Modèles : [BookingQuotaOverrideResponse](#m-BookingQuotaOverrideResponse)
- Code : `src/main/java/com/sni/bokaticowork/features/booking/controller/BookingController.java`, méthode `activateQuotaOverride`

| Paramètre | Où | Type | Requis | Défaut |
| --- | --- | --- | --- | --- |
| `overrideNumber` | chemin | `String` | oui |  |

<a id="r-patch-sni-api-v1-bookings-quota-overrides-overridenumber-deactivate"></a>
### PATCH /sni/api/v1/bookings/quota-overrides/{overrideNumber}/deactivate

- Accès : back-office : rôle d'administration et droit `BOOKING:UPDATE`
- Réponse : `BookingQuotaOverrideResponse`
- Modèles : [BookingQuotaOverrideResponse](#m-BookingQuotaOverrideResponse)
- Code : `src/main/java/com/sni/bokaticowork/features/booking/controller/BookingController.java`, méthode `deactivateQuotaOverride`

| Paramètre | Où | Type | Requis | Défaut |
| --- | --- | --- | --- | --- |
| `overrideNumber` | chemin | `String` | oui |  |

<a id="r-post-sni-api-v1-bookings-recurring"></a>
### POST /sni/api/v1/bookings/recurring

- Accès : back-office : rôle d'administration et droit `BOOKING:CREATE`
- Corps JSON (obligatoire) : `CreateRecurringBookingRequest`
- Réponse : `List<BookingResponse>`
- Modèles : [BookingResponse](#m-BookingResponse), [CreateRecurringBookingRequest](#m-CreateRecurringBookingRequest)
- Code : `src/main/java/com/sni/bokaticowork/features/booking/controller/BookingController.java`, méthode `createRecurring`

<a id="r-post-sni-api-v1-bookings-repair"></a>
### POST /sni/api/v1/bookings/repair

- Accès : back-office : rôle d'administration et droit `BOOKING:CREATE`
- Réponse : `BookingRepairResponse`
- Modèles : [BookingRepairResponse](#m-BookingRepairResponse)
- Code : `src/main/java/com/sni/bokaticowork/features/booking/controller/BookingController.java`, méthode `repair`

| Paramètre | Où | Type | Requis | Défaut |
| --- | --- | --- | --- | --- |
| `limit` | requête | `int` |  | 100 |

<a id="r-get-sni-api-v1-bookings-search"></a>
### GET /sni/api/v1/bookings/search

- Accès : back-office : rôle d'administration et droit `BOOKING:READ`
- Réponse : `List<BookingResponse>`
- Modèles : [BookingResponse](#m-BookingResponse)
- Code : `src/main/java/com/sni/bokaticowork/features/booking/controller/BookingController.java`, méthode `basicSearch`

| Paramètre | Où | Type | Requis | Défaut |
| --- | --- | --- | --- | --- |
| `query` | requête | `String` | oui |  |

<a id="r-post-sni-api-v1-bookings-suggestions"></a>
### POST /sni/api/v1/bookings/suggestions

- Accès : back-office : rôle d'administration et droit `BOOKING:CREATE`
- Corps JSON (obligatoire) : `BookingAvailabilityRequest`
- Réponse : `List<BookingSuggestionResponse>`
- Modèles : [BookingSuggestionResponse](#m-BookingSuggestionResponse), [BookingAvailabilityRequest](#m-BookingAvailabilityRequest)
- Code : `src/main/java/com/sni/bokaticowork/features/booking/controller/BookingController.java`, méthode `suggestions`

<a id="r-get-sni-api-v1-bookings-bookingnumber"></a>
### GET /sni/api/v1/bookings/{bookingNumber}

- Accès : back-office : rôle d'administration et droit `BOOKING:READ`
- Réponse : `BookingResponse`
- Modèles : [BookingResponse](#m-BookingResponse)
- Code : `src/main/java/com/sni/bokaticowork/features/booking/controller/BookingController.java`, méthode `get`

| Paramètre | Où | Type | Requis | Défaut |
| --- | --- | --- | --- | --- |
| `bookingNumber` | chemin | `String` | oui |  |

<a id="r-patch-sni-api-v1-bookings-bookingnumber-approve"></a>
### PATCH /sni/api/v1/bookings/{bookingNumber}/approve

- Accès : back-office : rôle d'administration et droit `BOOKING:UPDATE`
- Corps JSON (facultatif) : `BookingApprovalRequest`
- Réponse : `BookingResponse`
- Modèles : [BookingResponse](#m-BookingResponse), [BookingApprovalRequest](#m-BookingApprovalRequest)
- Code : `src/main/java/com/sni/bokaticowork/features/booking/controller/BookingController.java`, méthode `approve`

| Paramètre | Où | Type | Requis | Défaut |
| --- | --- | --- | --- | --- |
| `bookingNumber` | chemin | `String` | oui |  |

<a id="r-patch-sni-api-v1-bookings-bookingnumber-cancel"></a>
### PATCH /sni/api/v1/bookings/{bookingNumber}/cancel

- Accès : back-office : rôle d'administration et droit `BOOKING:CANCEL`
- Corps JSON (facultatif) : `BookingStatusChangeRequest`
- Réponse : `BookingResponse`
- Modèles : [BookingResponse](#m-BookingResponse), [BookingStatusChangeRequest](#m-BookingStatusChangeRequest)
- Code : `src/main/java/com/sni/bokaticowork/features/booking/controller/BookingController.java`, méthode `cancel`

| Paramètre | Où | Type | Requis | Défaut |
| --- | --- | --- | --- | --- |
| `bookingNumber` | chemin | `String` | oui |  |

<a id="r-patch-sni-api-v1-bookings-bookingnumber-change-resource"></a>
### PATCH /sni/api/v1/bookings/{bookingNumber}/change-resource

- Accès : back-office : rôle d'administration et droit `BOOKING:UPDATE`
- Corps JSON (obligatoire) : `BookingChangeResourceRequest`
- Réponse : `BookingResponse`
- Modèles : [BookingResponse](#m-BookingResponse), [BookingChangeResourceRequest](#m-BookingChangeResourceRequest)
- Code : `src/main/java/com/sni/bokaticowork/features/booking/controller/BookingController.java`, méthode `changeResource`

| Paramètre | Où | Type | Requis | Défaut |
| --- | --- | --- | --- | --- |
| `bookingNumber` | chemin | `String` | oui |  |

<a id="r-get-sni-api-v1-bookings-bookingnumber-change-resource-preview"></a>
### GET /sni/api/v1/bookings/{bookingNumber}/change-resource/preview

- Accès : back-office : rôle d'administration et droit `BOOKING:READ`
- Réponse : `BookingChangePreviewResponse`
- Modèles : [BookingChangePreviewResponse](#m-BookingChangePreviewResponse)
- Code : `src/main/java/com/sni/bokaticowork/features/booking/controller/BookingController.java`, méthode `previewChangeResource`

| Paramètre | Où | Type | Requis | Défaut |
| --- | --- | --- | --- | --- |
| `bookingNumber` | chemin | `String` | oui |  |
| `newResourceCode` | requête | `String` | oui |  |

<a id="r-patch-sni-api-v1-bookings-bookingnumber-check-in"></a>
### PATCH /sni/api/v1/bookings/{bookingNumber}/check-in

- Accès : back-office : rôle d'administration et droit `BOOKING:CHECKIN`
- Corps JSON (facultatif) : `BookingCheckRequest`
- Réponse : `BookingResponse`
- Modèles : [BookingResponse](#m-BookingResponse), [BookingCheckRequest](#m-BookingCheckRequest)
- Code : `src/main/java/com/sni/bokaticowork/features/booking/controller/BookingController.java`, méthode `checkIn`

| Paramètre | Où | Type | Requis | Défaut |
| --- | --- | --- | --- | --- |
| `bookingNumber` | chemin | `String` | oui |  |

<a id="r-patch-sni-api-v1-bookings-bookingnumber-check-out"></a>
### PATCH /sni/api/v1/bookings/{bookingNumber}/check-out

- Accès : back-office : rôle d'administration et droit `BOOKING:CHECKIN`
- Corps JSON (facultatif) : `BookingCheckRequest`
- Réponse : `BookingResponse`
- Modèles : [BookingResponse](#m-BookingResponse), [BookingCheckRequest](#m-BookingCheckRequest)
- Code : `src/main/java/com/sni/bokaticowork/features/booking/controller/BookingController.java`, méthode `checkOut`

| Paramètre | Où | Type | Requis | Défaut |
| --- | --- | --- | --- | --- |
| `bookingNumber` | chemin | `String` | oui |  |

<a id="r-patch-sni-api-v1-bookings-bookingnumber-complete"></a>
### PATCH /sni/api/v1/bookings/{bookingNumber}/complete

- Accès : back-office : rôle d'administration et droit `BOOKING:UPDATE`
- Corps JSON (facultatif) : `BookingStatusChangeRequest`
- Réponse : `BookingResponse`
- Modèles : [BookingResponse](#m-BookingResponse), [BookingStatusChangeRequest](#m-BookingStatusChangeRequest)
- Code : `src/main/java/com/sni/bokaticowork/features/booking/controller/BookingController.java`, méthode `complete`

| Paramètre | Où | Type | Requis | Défaut |
| --- | --- | --- | --- | --- |
| `bookingNumber` | chemin | `String` | oui |  |

<a id="r-patch-sni-api-v1-bookings-bookingnumber-confirm"></a>
### PATCH /sni/api/v1/bookings/{bookingNumber}/confirm

- Accès : back-office : rôle d'administration et droit `BOOKING:UPDATE`
- Corps JSON (facultatif) : `BookingStatusChangeRequest`
- Réponse : `BookingResponse`
- Modèles : [BookingResponse](#m-BookingResponse), [BookingStatusChangeRequest](#m-BookingStatusChangeRequest)
- Code : `src/main/java/com/sni/bokaticowork/features/booking/controller/BookingController.java`, méthode `confirm`

| Paramètre | Où | Type | Requis | Défaut |
| --- | --- | --- | --- | --- |
| `bookingNumber` | chemin | `String` | oui |  |

<a id="r-patch-sni-api-v1-bookings-bookingnumber-early-check-in"></a>
### PATCH /sni/api/v1/bookings/{bookingNumber}/early-check-in

- Accès : back-office : rôle d'administration et droit `BOOKING:CHECKIN`
- Corps JSON (facultatif) : `BookingCheckRequest`
- Réponse : `BookingResponse`
- Modèles : [BookingResponse](#m-BookingResponse), [BookingCheckRequest](#m-BookingCheckRequest)
- Code : `src/main/java/com/sni/bokaticowork/features/booking/controller/BookingController.java`, méthode `earlyCheckIn`

| Paramètre | Où | Type | Requis | Défaut |
| --- | --- | --- | --- | --- |
| `bookingNumber` | chemin | `String` | oui |  |

<a id="r-get-sni-api-v1-bookings-bookingnumber-events"></a>
### GET /sni/api/v1/bookings/{bookingNumber}/events

- Accès : back-office : rôle d'administration et droit `BOOKING:READ`
- Réponse : `List<BookingEventResponse>`
- Modèles : [BookingEventResponse](#m-BookingEventResponse)
- Code : `src/main/java/com/sni/bokaticowork/features/booking/controller/BookingController.java`, méthode `events`

| Paramètre | Où | Type | Requis | Défaut |
| --- | --- | --- | --- | --- |
| `bookingNumber` | chemin | `String` | oui |  |

<a id="r-get-sni-api-v1-bookings-bookingnumber-history"></a>
### GET /sni/api/v1/bookings/{bookingNumber}/history

- Accès : back-office : rôle d'administration et droit `BOOKING:READ`
- Réponse : `List<BookingStatusHistoryResponse>`
- Modèles : [BookingStatusHistoryResponse](#m-BookingStatusHistoryResponse)
- Code : `src/main/java/com/sni/bokaticowork/features/booking/controller/BookingController.java`, méthode `history`

| Paramètre | Où | Type | Requis | Défaut |
| --- | --- | --- | --- | --- |
| `bookingNumber` | chemin | `String` | oui |  |

<a id="r-patch-sni-api-v1-bookings-bookingnumber-no-show"></a>
### PATCH /sni/api/v1/bookings/{bookingNumber}/no-show

- Accès : back-office : rôle d'administration et droit `BOOKING:CANCEL`
- Corps JSON (facultatif) : `BookingStatusChangeRequest`
- Réponse : `BookingResponse`
- Modèles : [BookingResponse](#m-BookingResponse), [BookingStatusChangeRequest](#m-BookingStatusChangeRequest)
- Code : `src/main/java/com/sni/bokaticowork/features/booking/controller/BookingController.java`, méthode `noShow`

| Paramètre | Où | Type | Requis | Défaut |
| --- | --- | --- | --- | --- |
| `bookingNumber` | chemin | `String` | oui |  |

<a id="r-post-sni-api-v1-bookings-bookingnumber-notifications-reminder"></a>
### POST /sni/api/v1/bookings/{bookingNumber}/notifications/reminder

- Accès : back-office : rôle d'administration et droit `BOOKING:CREATE`
- Réponse : `Integer`
- Code : `src/main/java/com/sni/bokaticowork/features/booking/controller/BookingController.java`, méthode `queueReminder`

| Paramètre | Où | Type | Requis | Défaut |
| --- | --- | --- | --- | --- |
| `bookingNumber` | chemin | `String` | oui |  |
| `minutesBefore` | requête | `int` |  | 30 |

<a id="r-post-sni-api-v1-bookings-bookingnumber-participants"></a>
### POST /sni/api/v1/bookings/{bookingNumber}/participants

- Accès : back-office : rôle d'administration et droit `BOOKING:CREATE`
- Corps JSON (obligatoire) : `BookingParticipantRequest`
- Réponse : `BookingParticipantResponse`
- Modèles : [BookingParticipantResponse](#m-BookingParticipantResponse), [BookingParticipantRequest](#m-BookingParticipantRequest)
- Code : `src/main/java/com/sni/bokaticowork/features/booking/controller/BookingController.java`, méthode `addParticipant`

| Paramètre | Où | Type | Requis | Défaut |
| --- | --- | --- | --- | --- |
| `bookingNumber` | chemin | `String` | oui |  |

<a id="r-delete-sni-api-v1-bookings-bookingnumber-participants-participantid"></a>
### DELETE /sni/api/v1/bookings/{bookingNumber}/participants/{participantId}

- Accès : back-office : rôle d'administration et droit `BOOKING:UPDATE`
- Réponse : `BookingParticipantResponse`
- Modèles : [BookingParticipantResponse](#m-BookingParticipantResponse)
- Code : `src/main/java/com/sni/bokaticowork/features/booking/controller/BookingController.java`, méthode `removeParticipant`

| Paramètre | Où | Type | Requis | Défaut |
| --- | --- | --- | --- | --- |
| `bookingNumber` | chemin | `String` | oui |  |
| `participantId` | chemin | `Long` (code identifiant ou nombre) | oui |  |

<a id="r-post-sni-api-v1-bookings-bookingnumber-price-adjustment"></a>
### POST /sni/api/v1/bookings/{bookingNumber}/price-adjustment

- Accès : back-office : rôle d'administration et droit `BOOKING:CREATE`
- Corps JSON (obligatoire) : `BookingPriceAdjustmentRequest`
- Réponse : `BookingResponse`
- Modèles : [BookingResponse](#m-BookingResponse), [BookingPriceAdjustmentRequest](#m-BookingPriceAdjustmentRequest)
- Code : `src/main/java/com/sni/bokaticowork/features/booking/controller/BookingController.java`, méthode `adjustPrice`

| Paramètre | Où | Type | Requis | Défaut |
| --- | --- | --- | --- | --- |
| `bookingNumber` | chemin | `String` | oui |  |

<a id="r-patch-sni-api-v1-bookings-bookingnumber-reject"></a>
### PATCH /sni/api/v1/bookings/{bookingNumber}/reject

- Accès : back-office : rôle d'administration et droit `BOOKING:CANCEL`
- Corps JSON (facultatif) : `BookingApprovalRequest`
- Réponse : `BookingResponse`
- Modèles : [BookingResponse](#m-BookingResponse), [BookingApprovalRequest](#m-BookingApprovalRequest)
- Code : `src/main/java/com/sni/bokaticowork/features/booking/controller/BookingController.java`, méthode `reject`

| Paramètre | Où | Type | Requis | Défaut |
| --- | --- | --- | --- | --- |
| `bookingNumber` | chemin | `String` | oui |  |

<a id="r-patch-sni-api-v1-bookings-bookingnumber-reschedule"></a>
### PATCH /sni/api/v1/bookings/{bookingNumber}/reschedule

- Accès : back-office : rôle d'administration et droit `BOOKING:UPDATE`
- Corps JSON (obligatoire) : `BookingRescheduleRequest`
- Réponse : `BookingResponse`
- Modèles : [BookingResponse](#m-BookingResponse), [BookingRescheduleRequest](#m-BookingRescheduleRequest)
- Code : `src/main/java/com/sni/bokaticowork/features/booking/controller/BookingController.java`, méthode `reschedule`

| Paramètre | Où | Type | Requis | Défaut |
| --- | --- | --- | --- | --- |
| `bookingNumber` | chemin | `String` | oui |  |

<a id="r-get-sni-api-v1-bookings-bookingnumber-reschedule-preview"></a>
### GET /sni/api/v1/bookings/{bookingNumber}/reschedule/preview

- Accès : back-office : rôle d'administration et droit `BOOKING:READ`
- Réponse : `BookingChangePreviewResponse`
- Modèles : [BookingChangePreviewResponse](#m-BookingChangePreviewResponse)
- Code : `src/main/java/com/sni/bokaticowork/features/booking/controller/BookingController.java`, méthode `previewReschedule`

| Paramètre | Où | Type | Requis | Défaut |
| --- | --- | --- | --- | --- |
| `bookingNumber` | chemin | `String` | oui |  |
| `newStartedAt` | requête | `LocalDateTime` | oui |  |
| `newEndedAt` | requête | `LocalDateTime` | oui |  |

<a id="r-patch-sni-api-v1-bookings-bookingnumber-start"></a>
### PATCH /sni/api/v1/bookings/{bookingNumber}/start

- Accès : back-office : rôle d'administration et droit `BOOKING:UPDATE`
- Corps JSON (facultatif) : `BookingStatusChangeRequest`
- Réponse : `BookingResponse`
- Modèles : [BookingResponse](#m-BookingResponse), [BookingStatusChangeRequest](#m-BookingStatusChangeRequest)
- Code : `src/main/java/com/sni/bokaticowork/features/booking/controller/BookingController.java`, méthode `start`

| Paramètre | Où | Type | Requis | Défaut |
| --- | --- | --- | --- | --- |
| `bookingNumber` | chemin | `String` | oui |  |

<a id="r-patch-sni-api-v1-bookings-bookingnumber-transfer"></a>
### PATCH /sni/api/v1/bookings/{bookingNumber}/transfer

- Accès : back-office : rôle d'administration et droit `BOOKING:UPDATE`
- Corps JSON (obligatoire) : `BookingTransferRequest`
- Réponse : `BookingResponse`
- Modèles : [BookingResponse](#m-BookingResponse), [BookingTransferRequest](#m-BookingTransferRequest)
- Code : `src/main/java/com/sni/bokaticowork/features/booking/controller/BookingController.java`, méthode `transfer`

| Paramètre | Où | Type | Requis | Défaut |
| --- | --- | --- | --- | --- |
| `bookingNumber` | chemin | `String` | oui |  |

## Modèles

Les champs JSON de chaque type cité plus haut, et des types qu'ils contiennent.

<a id="m-BookingResponse"></a>
#### BookingResponse

| Champ | Type | Requis | Contraintes |
| --- | --- | --- | --- |
| `bookingNumber` | texte |  |  |
| `resourceCode` | texte |  |  |
| `resourceName` | texte |  |  |
| `resourceTypeCode` | texte |  |  |
| `resourceGroupCode` | texte |  |  |
| `ownerType` | enum : `MEMBER`, `CUSTOMER`, `BUSINESS_ENTITY` |  |  |
| `ownerCode` | texte |  |  |
| `contactName` | texte |  |  |
| `contactEmail` | texte |  |  |
| `contactPhone` | texte |  |  |
| `status` | enum : `DRAFT`, `PENDING_APPROVAL`, `PENDING_PAYMENT`, `REJECTED`, `CONFIRMED`, `IN_PROGRESS`, `COMPLETED`, `CANCELLED`, `NO_SHOW`, `EXPIRED` |  |  |
| `startedAt` | date-heure locale sans fuseau |  |  |
| `endedAt` | date-heure locale sans fuseau |  |  |
| `durationMinutes` | entier |  |  |
| `quantity` | entier |  |  |
| `bookingUnit` | enum : `HOUR`, `HALF_DAY`, `DAY`, `WEEK`, `MONTH` |  |  |
| `paymentMode` | enum : `DIRECT`, `WALLET`, `SUBSCRIPTION`, `PASS` |  |  |
| `paymentStatus` | enum : `COVERED`, `PENDING`, `PAID`, `CANCELLED` |  |  |
| `paymentStatusLabel` | texte |  |  |
| `subscriptionNumber` | texte |  |  |
| `passNumber` | texte |  |  |
| `entitlementCode` | texte |  |  |
| `unitPrice` | nombre décimal |  |  |
| `subtotalAmount` | nombre décimal |  |  |
| `totalAmount` | nombre décimal |  |  |
| `currency` | texte |  |  |
| `notes` | texte |  |  |
| `metadataJson` | texte |  |  |
| `checkInToken` | texte |  |  |
| `checkInQrValue` | texte |  |  |
| `virtualMeetingUrl` | texte |  |  |
| `confirmedAt` | date-heure ISO 8601 UTC |  |  |
| `completedAt` | date-heure ISO 8601 UTC |  |  |
| `cancelledAt` | date-heure ISO 8601 UTC |  |  |
| `createdAt` | date-heure ISO 8601 UTC |  |  |
| `lines` | [BookingLineResponse](#m-BookingLineResponse)[] |  |  |
| `participants` | [BookingParticipantResponse](#m-BookingParticipantResponse)[] |  |  |
| `resourceCapacity` | entier |  |  |
| `wholeResourceBooking` | booléen |  |  |
| `seatsLabel` | texte |  |  |
| `batchNumber` | texte |  |  |
| `modificationCount` | entier |  |  |
| `lastModifiedAt` | date-heure ISO 8601 UTC |  |  |
| `lastModification` | texte |  |  |
| `createdBy` | texte |  |  |
| `channel` | enum : `PORTAL`, `TEAM`, `PHONE`, `DESK`, `EMAIL`, `WHATSAPP` |  |  |
| `holdNumber` | texte |  |  |
| `recurrenceGroupNumber` | texte |  |  |
| `paymentDueAt` | date-heure locale sans fuseau |  |  |
| `paidAt` | date-heure ISO 8601 UTC |  |  |
| `checkedInAt` | date-heure ISO 8601 UTC |  |  |
| `checkedOutAt` | date-heure ISO 8601 UTC |  |  |
| `approvedBy` | texte |  |  |
| `approvedAt` | date-heure ISO 8601 UTC |  |  |
| `rejectedBy` | texte |  |  |
| `rejectedAt` | date-heure ISO 8601 UTC |  |  |
| `rejectionReason` | texte |  |  |
| `rejectionReasonCode` | texte |  |  |
| `cancellationReason` | texte |  |  |
| `cancellationReasonCode` | texte |  |  |
| `invoiceNumber` | texte |  |  |
| `extrasAmount` | nombre décimal |  |  |
| `grandTotal` | nombre décimal |  |  |
| `payOnSite` | booléen |  |  |
| `originalAmount` | nombre décimal |  |  |
| `priceAdjustmentAmount` | nombre décimal |  |  |
| `priceAdjustmentRate` | nombre décimal |  |  |
| `priceAdjustmentReason` | texte |  |  |
| `priceAdjustmentReasonCode` | texte |  |  |
| `priceAdjustmentBy` | texte |  |  |
| `priceAdjustmentStatus` | texte |  |  |
| `priceAdjustmentApprovalNumber` | texte |  |  |
| `leadNumber` | texte |  |  |
| `callNote` | texte |  |  |
| `attendanceAnswer` | texte |  |  |
| `attendanceAnsweredAt` | date-heure ISO 8601 UTC |  |  |
| `releasedEarlyAt` | date-heure ISO 8601 UTC |  |  |
| `depositAmount` | nombre décimal |  |  |
| `depositPaidAt` | date-heure ISO 8601 UTC |  |  |
| `roomLayout` | texte |  |  |
| `specialRequests` | texte |  |  |
| `internalNotes` | texte |  |  |
| `tags` | texte[] |  |  |
| `companyCoveredMinutes` | entier |  |  |
| `monthlyStatement` | booléen |  |  |
| `csatScore` | entier |  |  |
| `csatComment` | texte |  |  |
| `csatAt` | date-heure ISO 8601 UTC |  |  |

<a id="m-SubscriberType"></a>
#### SubscriberType

Énumération : `MEMBER`, `CUSTOMER`, `BUSINESS_ENTITY`

<a id="m-BookingStatus"></a>
#### BookingStatus

Énumération : `DRAFT`, `PENDING_APPROVAL`, `PENDING_PAYMENT`, `REJECTED`, `CONFIRMED`, `IN_PROGRESS`, `COMPLETED`, `CANCELLED`, `NO_SHOW`, `EXPIRED`

<a id="m-CreateBookingRequest"></a>
#### CreateBookingRequest

| Champ | Type | Requis | Contraintes |
| --- | --- | --- | --- |
| `resourceCode` | texte | oui | longueur min `1` |
| `memberId` | texte |  |  |
| `customerId` | texte |  |  |
| `businessCode` | texte |  |  |
| `email` | string (email) |  |  |
| `phone` | texte |  |  |
| `walkIn` | booléen |  |  |
| `contactName` | texte |  |  |
| `contactEmail` | string (email) |  |  |
| `contactPhone` | texte |  |  |
| `idempotencyKey` | texte |  |  |
| `holdNumber` | texte |  |  |
| `startedAt` | date-heure locale sans fuseau | oui |  |
| `endedAt` | date-heure locale sans fuseau | oui |  |
| `quantity` | entier |  | min `1` |
| `paymentMode` | enum : `DIRECT`, `WALLET`, `SUBSCRIPTION`, `PASS` | oui |  |
| `confirmImmediately` | booléen |  |  |
| `sendEmail` | booléen |  |  |
| `notes` | texte |  |  |
| `metadataJson` | texte |  |  |
| `bookingUnit` | enum : `HOUR`, `HALF_DAY`, `DAY`, `WEEK`, `MONTH` |  |  |
| `participants` | [BookingParticipantRequest](#m-BookingParticipantRequest)[] |  |  |
| `billingCompanyCode` | texte |  |  |
| `channel` | enum : `PORTAL`, `TEAM`, `PHONE`, `DESK`, `EMAIL`, `WHATSAPP` |  |  |
| `options` | [BookingOptionRequest](#m-BookingOptionRequest)[] |  |  |
| `payOnSite` | booléen |  |  |
| `priceAdjustment` | [BookingPriceAdjustmentRequest](#m-BookingPriceAdjustmentRequest) |  |  |
| `caller` | [BookingCallerRequest](#m-BookingCallerRequest) |  |  |
| `depositRate` | nombre décimal |  | min `1`, max `100` |

<a id="m-BookingBatchResponse-Summary"></a>
#### BookingBatchResponse.Summary

| Champ | Type | Requis | Contraintes |
| --- | --- | --- | --- |
| `batchNumber` | texte |  |  |
| `paymentMode` | enum : `DIRECT`, `WALLET`, `SUBSCRIPTION`, `PASS` |  |  |
| `billingCompanyCode` | texte |  |  |
| `bookingCount` | entier |  |  |
| `memberCount` | entier |  |  |
| `notes` | texte |  |  |
| `createdBy` | texte |  |  |
| `createdAt` | date-heure ISO 8601 UTC |  |  |

<a id="m-BookingBatchResponse"></a>
#### BookingBatchResponse

| Champ | Type | Requis | Contraintes |
| --- | --- | --- | --- |
| `batchNumber` | texte |  |  |
| `paymentMode` | enum : `DIRECT`, `WALLET`, `SUBSCRIPTION`, `PASS` |  |  |
| `billingCompanyCode` | texte |  |  |
| `bookingCount` | entier |  |  |
| `memberCount` | entier |  |  |
| `notes` | texte |  |  |
| `createdBy` | texte |  |  |
| `createdAt` | date-heure ISO 8601 UTC |  |  |
| `invoices` | [BookingBatchResponse.BatchInvoice](#m-BookingBatchResponse-BatchInvoice)[] |  |  |
| `uninvoicedBookingNumbers` | texte[] |  |  |
| `bookings` | [BookingResponse](#m-BookingResponse)[] |  |  |

<a id="m-CreateBookingBatchRequest"></a>
#### CreateBookingBatchRequest

| Champ | Type | Requis | Contraintes |
| --- | --- | --- | --- |
| `memberIds` | texte[] |  |  |
| `lines` | [CreateBookingBatchRequest.Line](#m-CreateBookingBatchRequest-Line)[] | oui | éléments min `0`, éléments max `50` |
| `paymentMode` | enum : `DIRECT`, `WALLET`, `SUBSCRIPTION`, `PASS` | oui |  |
| `billingCompanyCode` | texte |  |  |
| `confirmImmediately` | booléen |  |  |
| `sendEmail` | booléen |  |  |
| `notes` | texte |  |  |
| `idempotencyKey` | texte |  | longueur min `0`, longueur max `180` |

<a id="m-CancellationPolicyResponse"></a>
#### CancellationPolicyResponse

| Champ | Type | Requis | Contraintes |
| --- | --- | --- | --- |
| `id` | code identifiant (texte) |  |  |
| `hoursBeforeStart` | entier |  |  |
| `refundPercentage` | nombre décimal |  |  |
| `ruleOrder` | entier |  |  |
| `active` | booléen |  |  |

<a id="m-BookingAvailabilityResponse"></a>
#### BookingAvailabilityResponse

| Champ | Type | Requis | Contraintes |
| --- | --- | --- | --- |
| `resourceCode` | texte |  |  |
| `resourceName` | texte |  |  |
| `startedAt` | date-heure locale sans fuseau |  |  |
| `endedAt` | date-heure locale sans fuseau |  |  |
| `durationMinutes` | entier |  |  |
| `quantity` | entier |  |  |
| `available` | booléen |  |  |
| `remainingCapacity` | entier |  |  |
| `bookingUnit` | enum : `HOUR`, `HALF_DAY`, `DAY`, `WEEK`, `MONTH` |  |  |
| `unitPrice` | nombre décimal |  |  |
| `estimatedAmount` | nombre décimal |  |  |
| `currency` | texte |  |  |
| `message` | texte |  |  |
| `occupiedRanges` | [BookingAvailabilityResponse.OccupiedRange](#m-BookingAvailabilityResponse-OccupiedRange)[] |  |  |
| `priceDetail` | [BookingAvailabilityResponse.PriceDetail](#m-BookingAvailabilityResponse-PriceDetail) |  |  |

<a id="m-BookingAvailabilityRequest"></a>
#### BookingAvailabilityRequest

| Champ | Type | Requis | Contraintes |
| --- | --- | --- | --- |
| `resourceCode` | texte | oui | longueur min `1` |
| `memberId` | texte |  |  |
| `customerId` | texte |  |  |
| `businessCode` | texte |  |  |
| `email` | string (email) |  |  |
| `phone` | texte |  |  |
| `walkIn` | booléen |  |  |
| `contactName` | texte |  |  |
| `contactEmail` | string (email) |  |  |
| `contactPhone` | texte |  |  |
| `paymentMode` | enum : `DIRECT`, `WALLET`, `SUBSCRIPTION`, `PASS` |  |  |
| `startedAt` | date-heure locale sans fuseau | oui |  |
| `endedAt` | date-heure locale sans fuseau | oui |  |
| `quantity` | entier |  | min `1` |
| `bookingUnit` | enum : `HOUR`, `HALF_DAY`, `DAY`, `WEEK`, `MONTH` |  |  |
| `billingCompanyCode` | texte |  |  |

<a id="m-BookingCheckRequest"></a>
#### BookingCheckRequest

| Champ | Type | Requis | Contraintes |
| --- | --- | --- | --- |
| `actor` | texte |  |  |
| `note` | texte |  |  |
| `sendEmail` | booléen |  |  |

<a id="m-BookingHoldResponse"></a>
#### BookingHoldResponse

| Champ | Type | Requis | Contraintes |
| --- | --- | --- | --- |
| `holdNumber` | texte |  |  |
| `resourceCode` | texte |  |  |
| `ownerType` | enum : `MEMBER`, `CUSTOMER`, `BUSINESS_ENTITY` |  |  |
| `ownerCode` | texte |  |  |
| `startedAt` | date-heure locale sans fuseau |  |  |
| `endedAt` | date-heure locale sans fuseau |  |  |
| `quantity` | entier |  |  |
| `status` | enum : `ACTIVE`, `CONFIRMED`, `RELEASED`, `EXPIRED` |  |  |
| `expiresAt` | date-heure ISO 8601 UTC |  |  |

<a id="m-CreateBookingHoldRequest"></a>
#### CreateBookingHoldRequest

| Champ | Type | Requis | Contraintes |
| --- | --- | --- | --- |
| `resourceCode` | texte | oui | longueur min `1` |
| `memberId` | texte |  |  |
| `customerId` | texte |  |  |
| `businessCode` | texte |  |  |
| `email` | string (email) |  |  |
| `phone` | texte |  |  |
| `walkIn` | booléen |  |  |
| `contactName` | texte |  |  |
| `contactEmail` | string (email) |  |  |
| `contactPhone` | texte |  |  |
| `startedAt` | date-heure locale sans fuseau | oui |  |
| `endedAt` | date-heure locale sans fuseau | oui |  |
| `quantity` | entier |  | min `1` |
| `ttlMinutes` | entier |  |  |
| `idempotencyKey` | texte |  |  |

<a id="m-BookingMetricsOverviewResponse"></a>
#### BookingMetricsOverviewResponse

| Champ | Type | Requis | Contraintes |
| --- | --- | --- | --- |
| `draftBookings` | entier int64 (texte au-delà de 2^53) |  |  |
| `pendingApprovalBookings` | entier int64 (texte au-delà de 2^53) |  |  |
| `confirmedBookings` | entier int64 (texte au-delà de 2^53) |  |  |
| `completedBookings` | entier int64 (texte au-delà de 2^53) |  |  |
| `cancelledBookings` | entier int64 (texte au-delà de 2^53) |  |  |
| `noShowBookings` | entier int64 (texte au-delà de 2^53) |  |  |
| `activeHolds` | entier int64 (texte au-delà de 2^53) |  |  |
| `confirmedAmount` | nombre décimal |  |  |
| `completedAmount` | nombre décimal |  |  |

<a id="m-BookingAudiencePolicyResponse"></a>
#### BookingAudiencePolicyResponse

| Champ | Type | Requis | Contraintes |
| --- | --- | --- | --- |
| `policyNumber` | texte |  |  |
| `audienceType` | enum : `MEMBER`, `CUSTOMER`, `BUSINESS_ENTITY` |  |  |
| `resourceTypeCode` | texte |  |  |
| `resourceGroupCode` | texte |  |  |
| `approvalRequired` | booléen |  |  |
| `maxActiveBookings` | entier |  |  |
| `maxBookingsPerDay` | entier |  |  |
| `maxBookingsPerWeek` | entier |  |  |
| `maxBookingsPerMonth` | entier |  |  |
| `maxNoShowsPerMonth` | entier |  |  |
| `minBookingNoticeMinutes` | entier |  |  |
| `maxBookingDurationMinutes` | entier |  |  |
| `active` | booléen |  |  |

<a id="m-CreateBookingAudiencePolicyRequest"></a>
#### CreateBookingAudiencePolicyRequest

| Champ | Type | Requis | Contraintes |
| --- | --- | --- | --- |
| `audienceType` | enum : `MEMBER`, `CUSTOMER`, `BUSINESS_ENTITY` | oui |  |
| `resourceTypeCode` | texte |  |  |
| `resourceGroupCode` | texte |  |  |
| `approvalRequired` | booléen |  |  |
| `maxActiveBookings` | entier |  |  |
| `maxBookingsPerDay` | entier |  |  |
| `maxBookingsPerWeek` | entier |  |  |
| `maxBookingsPerMonth` | entier |  |  |
| `maxNoShowsPerMonth` | entier |  |  |
| `minBookingNoticeMinutes` | entier |  |  |
| `maxBookingDurationMinutes` | entier |  |  |
| `active` | booléen |  |  |

<a id="m-BookingQuotaOverrideResponse"></a>
#### BookingQuotaOverrideResponse

| Champ | Type | Requis | Contraintes |
| --- | --- | --- | --- |
| `overrideNumber` | texte |  |  |
| `ownerType` | enum : `MEMBER`, `CUSTOMER`, `BUSINESS_ENTITY` |  |  |
| `ownerCode` | texte |  |  |
| `resourceCode` | texte |  |  |
| `extraActiveBookings` | entier |  |  |
| `extraBookingsPerDay` | entier |  |  |
| `extraBookingsPerWeek` | entier |  |  |
| `extraBookingsPerMonth` | entier |  |  |
| `reason` | texte |  |  |
| `approvedBy` | texte |  |  |
| `validFrom` | date-heure ISO 8601 UTC |  |  |
| `validUntil` | date-heure ISO 8601 UTC |  |  |
| `active` | booléen |  |  |

<a id="m-CreateBookingQuotaOverrideRequest"></a>
#### CreateBookingQuotaOverrideRequest

| Champ | Type | Requis | Contraintes |
| --- | --- | --- | --- |
| `memberId` | texte |  |  |
| `customerId` | texte |  |  |
| `businessCode` | texte |  |  |
| `email` | string (email) |  |  |
| `phone` | texte |  |  |
| `resourceCode` | texte |  |  |
| `extraActiveBookings` | entier |  |  |
| `extraBookingsPerDay` | entier |  |  |
| `extraBookingsPerWeek` | entier |  |  |
| `extraBookingsPerMonth` | entier |  |  |
| `reason` | texte |  |  |
| `approvedBy` | texte |  |  |
| `validFrom` | date-heure ISO 8601 UTC |  |  |
| `validUntil` | date-heure ISO 8601 UTC |  |  |

<a id="m-UpdateBookingQuotaOverrideRequest"></a>
#### UpdateBookingQuotaOverrideRequest

| Champ | Type | Requis | Contraintes |
| --- | --- | --- | --- |
| `resourceCode` | texte |  |  |
| `extraActiveBookings` | entier |  |  |
| `extraBookingsPerDay` | entier |  |  |
| `extraBookingsPerWeek` | entier |  |  |
| `extraBookingsPerMonth` | entier |  |  |
| `reason` | texte |  |  |
| `validFrom` | date-heure ISO 8601 UTC |  |  |
| `validUntil` | date-heure ISO 8601 UTC |  |  |

<a id="m-CreateRecurringBookingRequest"></a>
#### CreateRecurringBookingRequest

| Champ | Type | Requis | Contraintes |
| --- | --- | --- | --- |
| `booking` | [CreateBookingRequest](#m-CreateBookingRequest) | oui |  |
| `frequency` | enum : `DAILY`, `WEEKLY`, `MONTHLY` | oui |  |
| `intervalValue` | entier |  | min `1` |
| `occurrences` | entier |  | min `2`, max `60` |
| `endDate` | date AAAA-MM-JJ |  |  |
| `excludedDates` | date AAAA-MM-JJ[] |  |  |

<a id="m-BookingRepairResponse"></a>
#### BookingRepairResponse

| Champ | Type | Requis | Contraintes |
| --- | --- | --- | --- |
| `inspected` | entier |  |  |
| `repaired` | entier |  |  |
| `failed` | entier |  |  |

<a id="m-BookingSuggestionResponse"></a>
#### BookingSuggestionResponse

| Champ | Type | Requis | Contraintes |
| --- | --- | --- | --- |
| `resourceCode` | texte |  |  |
| `resourceName` | texte |  |  |
| `startedAt` | date-heure locale sans fuseau |  |  |
| `endedAt` | date-heure locale sans fuseau |  |  |
| `remainingCapacity` | entier |  |  |
| `estimatedAmount` | nombre décimal |  |  |
| `reason` | texte |  |  |

<a id="m-BookingApprovalRequest"></a>
#### BookingApprovalRequest

| Champ | Type | Requis | Contraintes |
| --- | --- | --- | --- |
| `actor` | texte |  |  |
| `reason` | texte |  |  |
| `sendEmail` | booléen |  |  |
| `reasonCode` | texte |  |  |
| `reasonText` | texte |  |  |

<a id="m-BookingStatusChangeRequest"></a>
#### BookingStatusChangeRequest

| Champ | Type | Requis | Contraintes |
| --- | --- | --- | --- |
| `changedBy` | texte |  |  |
| `reason` | texte |  |  |
| `sendEmail` | booléen |  |  |
| `reasonCode` | texte |  |  |
| `reasonText` | texte |  |  |

<a id="m-BookingChangeResourceRequest"></a>
#### BookingChangeResourceRequest

| Champ | Type | Requis | Contraintes |
| --- | --- | --- | --- |
| `newResourceCode` | texte | oui | longueur min `1` |
| `actor` | texte |  |  |
| `note` | texte |  |  |
| `sendEmail` | booléen |  |  |
| `acceptPriceChange` | booléen |  |  |

<a id="m-BookingChangePreviewResponse"></a>
#### BookingChangePreviewResponse

| Champ | Type | Requis | Contraintes |
| --- | --- | --- | --- |
| `bookingNumber` | texte |  |  |
| `currentAmount` | nombre décimal |  |  |
| `newAmount` | nombre décimal |  |  |
| `difference` | nombre décimal |  |  |
| `change` | texte |  |  |
| `currency` | texte |  |  |
| `invoiced` | booléen |  |  |
| `modificationCount` | entier |  |  |
| `lastModifiedAt` | date-heure ISO 8601 UTC |  |  |
| `lastModification` | texte |  |  |

<a id="m-BookingEventResponse"></a>
#### BookingEventResponse

| Champ | Type | Requis | Contraintes |
| --- | --- | --- | --- |
| `eventNumber` | texte |  |  |
| `bookingNumber` | texte |  |  |
| `eventType` | enum : `BOOKING_CREATED`, `BOOKING_HOLD_CREATED`, `BOOKING_HOLD_EXPIRED`, `BOOKING_CONFIRMED`, `BOOKING_APPROVED`, `BOOKING_REJECTED`, `BOOKING_STARTED`, `BOOKING_CHECKED_IN`, `BOOKING_CHECKED_OUT`, `BOOKING_COMPLETED`, `BOOKING_CANCELLED`, `BOOKING_NO_SHOW`, `RESOURCE_RESERVED`, `RESOURCE_RELEASED`, `ENTITLEMENT_RESERVED`, `ENTITLEMENT_CONSUMED`, `ENTITLEMENT_RELEASED`, `USAGE_RECORDED`, `EMAIL_QUEUED`, `EMAIL_SENT`, `EMAIL_FAILED`, `REPAIR_APPLIED`, `QUOTA_OVERRIDE_APPLIED`, `BOOKING_RESCHEDULED`, `BOOKING_PRICE_ADJUSTED`, `BOOKING_TRANSFERRED`, `BOOKING_RESOURCE_CHANGED`, `USAGE_RULES_ACCEPTED`, `END_REPORT_RECORDED`, `BOOKING_PARTICIPANT_ADDED`, `BOOKING_PARTICIPANT_REMOVED`, `BOOKING_PAYMENT_REMINDER`, `BOOKING_PHONE_CALL`, `BOOKING_LEAD_CONVERTED`, `BOOKING_ATTENDANCE_CONFIRMED`, `BOOKING_EARLY_RELEASED`, `BOOKING_PARTICIPANT_INVITED`, `BOOKING_PARTICIPANT_ANSWERED`, `BOOKING_PARTICIPANT_CHECKED_IN`, `BOOKING_EXTENDED` |  |  |
| `title` | texte |  |  |
| `description` | texte |  |  |
| `payloadJson` | texte |  |  |
| `createdAt` | date-heure ISO 8601 UTC |  |  |

<a id="m-BookingStatusHistoryResponse"></a>
#### BookingStatusHistoryResponse

| Champ | Type | Requis | Contraintes |
| --- | --- | --- | --- |
| `fromStatus` | enum : `DRAFT`, `PENDING_APPROVAL`, `PENDING_PAYMENT`, `REJECTED`, `CONFIRMED`, `IN_PROGRESS`, `COMPLETED`, `CANCELLED`, `NO_SHOW`, `EXPIRED` |  |  |
| `toStatus` | enum : `DRAFT`, `PENDING_APPROVAL`, `PENDING_PAYMENT`, `REJECTED`, `CONFIRMED`, `IN_PROGRESS`, `COMPLETED`, `CANCELLED`, `NO_SHOW`, `EXPIRED` |  |  |
| `changedBy` | texte |  |  |
| `reason` | texte |  |  |
| `changedAt` | date-heure ISO 8601 UTC |  |  |

<a id="m-BookingParticipantResponse"></a>
#### BookingParticipantResponse

| Champ | Type | Requis | Contraintes |
| --- | --- | --- | --- |
| `id` | code identifiant (texte) |  |  |
| `memberCode` | texte |  |  |
| `name` | texte |  |  |
| `email` | texte |  |  |
| `phone` | texte |  |  |
| `role` | enum : `HOST`, `GUEST`, `ORGANIZER`, `MEMBER` |  |  |
| `status` | enum : `INVITED`, `CONFIRMED`, `DECLINED`, `REMOVED` |  |  |
| `invitedAt` | date-heure ISO 8601 UTC |  |  |
| `respondedAt` | date-heure ISO 8601 UTC |  |  |
| `checkedInAt` | date-heure ISO 8601 UTC |  |  |

<a id="m-BookingParticipantRequest"></a>
#### BookingParticipantRequest

| Champ | Type | Requis | Contraintes |
| --- | --- | --- | --- |
| `memberCode` | texte |  |  |
| `name` | texte |  |  |
| `email` | texte |  |  |
| `phone` | texte |  |  |
| `role` | enum : `HOST`, `GUEST`, `ORGANIZER`, `MEMBER` |  |  |

<a id="m-BookingPriceAdjustmentRequest"></a>
#### BookingPriceAdjustmentRequest

| Champ | Type | Requis | Contraintes |
| --- | --- | --- | --- |
| `discountRate` | nombre décimal |  | min `0.01`, max `100` |
| `newAmount` | nombre décimal |  | min `0` |
| `reasonCode` | texte |  | longueur min `0`, longueur max `60` |
| `reasonText` | texte |  | longueur min `0`, longueur max `500` |

<a id="m-BookingRescheduleRequest"></a>
#### BookingRescheduleRequest

| Champ | Type | Requis | Contraintes |
| --- | --- | --- | --- |
| `newStartedAt` | date-heure locale sans fuseau | oui |  |
| `newEndedAt` | date-heure locale sans fuseau | oui |  |
| `actor` | texte |  |  |
| `note` | texte |  |  |
| `sendEmail` | booléen |  |  |
| `acceptPriceChange` | booléen |  |  |

<a id="m-BookingTransferRequest"></a>
#### BookingTransferRequest

| Champ | Type | Requis | Contraintes |
| --- | --- | --- | --- |
| `newOwnerType` | enum : `MEMBER`, `CUSTOMER`, `BUSINESS_ENTITY` | oui |  |
| `newOwnerCode` | texte | oui | longueur min `1` |
| `newContactName` | texte |  |  |
| `newContactEmail` | texte |  |  |
| `newContactPhone` | texte |  |  |
| `actor` | texte |  |  |
| `note` | texte |  |  |
| `sendEmail` | booléen |  |  |

<a id="m-BookingLineResponse"></a>
#### BookingLineResponse

| Champ | Type | Requis | Contraintes |
| --- | --- | --- | --- |
| `id` | code identifiant (texte) |  |  |
| `lineType` | enum : `RESOURCE`, `ENTITLEMENT`, `BILLABLE`, `SERVICE`, `AMENITY`, `PARTICIPANT`, `DEPOSIT`, `OVERRUN`, `NO_SHOW`, `DISCOUNT` |  |  |
| `description` | texte |  |  |
| `quantity` | nombre décimal |  |  |
| `unit` | enum : `HOUR`, `HALF_DAY`, `DAY`, `WEEK`, `MONTH` |  |  |
| `unitPrice` | nombre décimal |  |  |
| `amount` | nombre décimal |  |  |
| `currency` | texte |  |  |
| `entitlementCode` | texte |  |  |
| `billableNumber` | texte |  |  |

<a id="m-BookingOptionRequest"></a>
#### BookingOptionRequest

| Champ | Type | Requis | Contraintes |
| --- | --- | --- | --- |
| `kind` | texte |  |  |
| `code` | texte |  |  |
| `quantity` | entier |  |  |

<a id="m-BookingCallerRequest"></a>
#### BookingCallerRequest

| Champ | Type | Requis | Contraintes |
| --- | --- | --- | --- |
| `fullName` | texte |  | longueur min `0`, longueur max `160` |
| `phone` | texte |  | longueur min `0`, longueur max `40` |
| `email` | string (email) |  | longueur min `0`, longueur max `160` |
| `company` | texte |  | longueur min `0`, longueur max `160` |
| `callNote` | texte |  | longueur min `0`, longueur max `1000` |
| `leadNumber` | texte |  | longueur min `0`, longueur max `80` |
| `createLead` | booléen |  |  |

<a id="m-BookingBatchResponse-BatchInvoice"></a>
#### BookingBatchResponse.BatchInvoice

| Champ | Type | Requis | Contraintes |
| --- | --- | --- | --- |
| `documentNumber` | texte |  |  |
| `status` | enum : `DRAFT`, `ISSUED`, `VALIDATED`, `SENT`, `VIEWED`, `NEGOTIATION`, `ACCEPTED`, `DEPOSIT_REQUESTED`, `DEPOSIT_PAID`, `REJECTED`, `EXPIRED`, `CONVERTED`, `PARTIALLY_PAID`, `PAID`, `OVERDUE`, `CANCELLED`, `REFUNDED`, `APPLIED`, `WRITTEN_OFF` |  |  |
| `customerType` | texte |  |  |
| `customerCode` | texte |  |  |
| `customerName` | texte |  |  |
| `totalAmount` | nombre décimal |  |  |
| `paidAmount` | nombre décimal |  |  |
| `balanceDue` | nombre décimal |  |  |
| `currency` | texte |  |  |
| `bookingNumbers` | texte[] |  |  |

<a id="m-CreateBookingBatchRequest-Line"></a>
#### CreateBookingBatchRequest.Line

| Champ | Type | Requis | Contraintes |
| --- | --- | --- | --- |
| `resourceCode` | texte | oui | longueur min `1` |
| `startedAt` | date-heure locale sans fuseau | oui |  |
| `endedAt` | date-heure locale sans fuseau | oui |  |
| `quantity` | entier |  | min `1` |
| `bookingUnit` | enum : `HOUR`, `HALF_DAY`, `DAY`, `WEEK`, `MONTH` |  |  |
| `memberIds` | texte[] |  |  |
| `notes` | texte |  |  |
| `participants` | [BookingParticipantRequest](#m-BookingParticipantRequest)[] |  |  |

<a id="m-BookingAvailabilityResponse-OccupiedRange"></a>
#### BookingAvailabilityResponse.OccupiedRange

| Champ | Type | Requis | Contraintes |
| --- | --- | --- | --- |
| `startedAt` | date-heure locale sans fuseau |  |  |
| `endedAt` | date-heure locale sans fuseau |  |  |
| `reason` | texte |  |  |
| `bookingNumbers` | texte[] |  |  |

<a id="m-BookingAvailabilityResponse-PriceDetail"></a>
#### BookingAvailabilityResponse.PriceDetail

| Champ | Type | Requis | Contraintes |
| --- | --- | --- | --- |
| `units` | nombre décimal |  |  |
| `multiplier` | entier |  |  |
| `lines` | [PriceResult.Line](#m-PriceResult-Line)[] |  |  |
| `alternatives` | [PriceResult.Alternative](#m-PriceResult-Alternative)[] |  |  |
| `explanation` | texte[] |  |  |

<a id="m-PriceResult-Line"></a>
#### PriceResult.Line

| Champ | Type | Requis | Contraintes |
| --- | --- | --- | --- |
| `from` | texte |  |  |
| `to` | texte |  |  |
| `units` | nombre décimal |  |  |
| `unitPrice` | nombre décimal |  |  |
| `baseRuleId` | code identifiant (texte) |  |  |
| `baseRuleLabel` | texte |  |  |
| `adjustments` | [PriceResult.Adjustment](#m-PriceResult-Adjustment)[] |  |  |
| `amount` | nombre décimal |  |  |
| `unit` | enum : `HOUR`, `HALF_DAY`, `DAY`, `WEEK`, `MONTH` |  |  |

<a id="m-PriceResult-Alternative"></a>
#### PriceResult.Alternative

| Champ | Type | Requis | Contraintes |
| --- | --- | --- | --- |
| `unit` | enum : `HOUR`, `HALF_DAY`, `DAY`, `WEEK`, `MONTH` |  |  |
| `amount` | nombre décimal |  |  |
| `chosen` | booléen |  |  |

<a id="m-PriceResult-Adjustment"></a>
#### PriceResult.Adjustment

| Champ | Type | Requis | Contraintes |
| --- | --- | --- | --- |
| `ruleId` | code identifiant (texte) |  |  |
| `label` | texte |  |  |
| `type` | texte |  |  |
| `value` | entier |  |  |
