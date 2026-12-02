# Volunteer recommendations implementation plan

**Goal:** Recommend every eligible volunteer tied for the fewest active fundraiser assignments in the existing assignment form.

**Spec:** The approved conversation: active volunteers of the fundraiser's fund, excluding volunteers already actively assigned to that fundraiser; count ACTIVE assignments only; ties return all minimum-load candidates; no new endpoint and no automatic assignment.

**Architecture:** Preserve existing access and eligibility checks in `FundraiserAssignmentWebController`. Add `VolunteerRecommendationService` to rank eligible members using one aggregate repository query. Render workload and recommendation labels in the current Thymeleaf select.

**Tech stack:** Existing Spring MVC, Spring Data JPA, Thymeleaf, JUnit and Mockito.

## Steps

- [x] Add tests: minimum load, ties, zero assignments, empty candidates, ignored historical assignments and excluded volunteer IDs. Observe the form test fail before UI integration.
- [x] Add aggregate query in `FundraiserAssignmentRepository` and implement `VolunteerRecommendationService` without per-volunteer database queries.
- [x] Integrate recommendations into the current controller and template. Test rendered labels, eligibility, free selection and existing access restrictions.
- [x] Run focused service, repository, MVC and assignment regression tests; inspect the final diff.

## Verification

`mvnw.cmd -Dtest=VolunteerRecommendationServiceTest,FundraiserAssignmentRepositoryTest,FundraiserAssignmentWebTest,FundraiserAssignmentServiceImplTest,FundraiserAssignmentControllerTest,ModulithTest test`: 32 tests passed, zero failures/errors/skips. HTML rendering checked through MockMvc; no manual browser run performed.

## Constraints

- Recommendations are advisory and reflect current database state when the form is rendered.
- Retain manual selection, CSRF protection and server-side assignment validation.
- Do not add dependencies, endpoints or database migrations.
