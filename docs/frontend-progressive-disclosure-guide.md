# Frontend Progressive Disclosure Guide for ShareCart

This guide explains how to use progressive disclosure in the Flutter frontend while keeping the backend as the source of truth.

## 1. Core idea

Progressive disclosure means showing the simplest, highest-value information first and revealing more detail only when the user asks for it or when the detail becomes relevant.

For ShareCart, this works well for:
- shopping lists
- members and invites
- item details
- price comparison
- verification flow
- account information

## 2. Recommended UI pattern

### Summary layer (always visible)
Show only essential information:
- name
- count/status
- short summary label
- quick action button
- empty state or loading state

### Detail layer (expanded on tap)
Reveal deeper data when user expands a card or section:
- list members
- item breakdown
- price history
- invite link info
- verification result message

### Action layer
Keep action buttons visible but not too prominent when they are destructive or risky:
- delete item
- accept invite
- resend verification
- compare prices

## 3. Frontend structure example

```dart
class ShareCartSummaryCard extends StatelessWidget {
  final String title;
  final String subtitle;
  final int count;
  final bool isExpanded;
  final VoidCallback onTap;

  const ShareCartSummaryCard({
    required this.title,
    required this.subtitle,
    required this.count,
    required this.isExpanded,
    required this.onTap,
  });

  @override
  Widget build(BuildContext context) {
    return GestureDetector(
      onTap: onTap,
      child: Card(
        child: Padding(
          padding: const EdgeInsets.all(16),
          child: Row(
            mainAxisAlignment: MainAxisAlignment.spaceBetween,
            children: [
              Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Text(title),
                  Text(subtitle),
                ],
              ),
              Row(
                children: [
                  Text('$count'),
                  Icon(isExpanded ? Icons.expand_less : Icons.expand_more),
                ],
              )
            ],
          ),
        ),
      ),
    );
  }
}
```

## 4. Safe data handling rules

### Rule 1: Summary first, details later
Load only the minimum data needed to render the summary screen.

### Rule 2: Validate before rendering section content
Do not render details if required fields are missing.

### Rule 3: Use backend as source of truth
The UI can hide complexity, but the backend still owns:
- permissions
- validation
- auth
- correctness

### Rule 4: Handle empty and error states
If no data exists, show a friendly empty state instead of blank widgets.

## 5. Decision prompts for the frontend

Use these prompts before showing or expanding a section.

### Prompt A: Is the required data present?

```text
If a section needs name, id, or status to render correctly, check that these values exist before showing the detail section.
If they are missing, show a loading state or empty state instead of breaking the UI.
```

Checks:
- id exists
- name or title exists when required
- status exists when it controls UI logic
- nested object fields are not null

### Prompt B: Is the user allowed to view it?

```text
If the user is not authenticated or the resource is not owned by the user, hide the content and show an access error.
```

Checks:
- token exists
- backend response indicates success
- user id matches expected owner

### Prompt C: Is the data stale?

```text
If cached data is older than the allowed freshness window, refresh the data before showing expanded details.
```

Checks:
- lastFetched timestamp exists
- interval since fetch is acceptable
- backend version is still valid

### Prompt D: Is the section empty?

```text
If the list or detail payload is empty, show an empty state instead of a blank section.
```

Checks:
- list length is 0
- optional arrays are null or empty
- no results returned from backend

### Prompt E: Is the backend response valid?

```text
If the backend response is missing required keys or contains invalid values, do not render the section and show a retry or fallback state.
```

Checks:
- success flag is true
- expected keys are present
- item objects are non-null
- arrays are not malformed

### Prompt F: Does the section contain critical actions?

```text
If the section contains actions like delete, accept invite, or verify email, ensure those actions remain visible and understandable even when the section is collapsed.
```

Checks:
- destructive actions are clearly labeled
- warnings are visible
- there is a clear trigger for the action

## 6. Example for ShareCart features

### Shopping list card
Summary visible:
- list name
- item count
- member count

Expanded details:
- members
- recent items
- invite status
- quick actions

### Item card
Summary visible:
- item name
- price or status
- quantity

Expanded details:
- full metadata
- added by
- notes
- price history

### Invite card
Summary visible:
- invited user email
- status

Expanded details:
- invite link
- expiration
- accepted date
- network status

### Verification card
Summary visible:
- email verification required
- resend option

Expanded details:
- resend action state
- token expiration note
- error handling

## 7. Good UX rules

- collapse detail sections by default
- only expand when the user asks
- keep the actions obvious
- do not hide critical warnings
- show empty states instead of blank containers
- keep summary data meaningful

## 8. Backend concern to remember

Progressive disclosure should not weaken backend rules.

The backend still needs to enforce:
- JWT validation
- access control
- correct API contracts
- valid payloads
- proper error handling

The frontend may hide some complexity, but the backend is still the source of truth.

## 9. Quick reusable pattern

```dart
bool hasValidSummaryData(dynamic data) {
  if (data == null) return false;
  return data['id'] != null && data['name'] != null;
}

bool isUserAllowed(dynamic response) {
  return response != null && response['success'] == true;
}

bool isEmptyResult(dynamic data) {
  if (data == null) return true;
  if (data is List) return data.isEmpty;
  if (data is Map) return data.isEmpty;
  return false;
}
```

## 10. Final recommendation

Use progressive disclosure in the frontend for clarity and lower cognitive load, but keep the backend responsible for correctness and security.

A good app rule is:

- hide complexity in the UI
- keep correctness in the backend
- validate before render
- show empty and error states clearly

This pattern is safe and reusable for ShareCart.
