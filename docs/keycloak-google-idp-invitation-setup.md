# Keycloak Google IdP Setup for Invitation Onboarding

This runbook configures Google login in Keycloak so only invited users can complete OAuth invitation acceptance.

## Preconditions

- Realm is available and used by profile-service.
- Invited users are pre-provisioned by profile-service as enabled users without a password.
- Roles `TEACHER` and `STUDENT` exist in the realm.

## 1. Configure Google Identity Provider

1. Open Keycloak Admin Console.
2. Go to `Identity Providers` and choose `Google`.
3. Set Google Client ID and Client Secret.
4. Enable `Trust Email`.
5. Save provider.

## 2. Enforce Invited-Only First Login

1. Go to `Authentication` -> `Flows`.
2. Copy the `First Broker Login` flow into a custom flow, for example `Invited First Broker Login`.
3. In the new flow, ensure there is a review step that can deny unmatched users.
4. Add logic (authenticator or script) that:
   - Finds an existing Keycloak user by brokered email.
   - Allows login only if a matching pre-provisioned invited user exists.
   - Denies login when no invited user exists.
5. Configure the Google provider to use this custom first login flow.

## 3. Linking Behavior

- Keep `Trust Email` enabled so Keycloak can link the Google identity to the existing invited account by verified email.
- Do not auto-create accounts for non-invited emails.

## 4. Validation Checklist

- Invited email via Google can authenticate and receives Keycloak JWT.
- Non-invited email via Google is denied in broker first login flow.
- First Google login for an invited user can create the local profile only when JWT `sub` or email matches a pending invitation.
- Backend endpoint `POST /invitations/accept-oauth` succeeds only when JWT `sub` equals invitation `invitedUserId`.
