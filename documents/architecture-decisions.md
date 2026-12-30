# Secvisogram 2.0 - Architecture and REST interface

## 1 Introduction and Goals

An application has to be created that allows the management of CSAF document.
This application should have an interface according to the REST paradigm.

### Requirements Overview

The system must provide all functionality described in the
`Leistungsbeschreibung Secvisogram 2.0`. This includes the functionality of a
CSAF management system as
described in [Common Security Advisory Framework Version 2.0](https://docs.oasis-open.org/csaf/csaf/v2.0/csd01/csaf-v2.0-csd01.html#9112-conformance-clause-12-csaf-management-system).

This includes:

- list all CSAF documents within the system
- search for CSAF documents
- delete CSAF documents from the system
- add new CSAF documents to the system
- comment on CSAF documents and answer to these comments in the system
- export CSAF documents to HTML, Markdown and PDF.
  - Provide a customisable template for the export  
  - The template should provide at least the company logo as a configuration option

The CSAF 2.1 draft extends these requirements in
[Conformance Clause 6: CSAF Content Management System](https://docs.oasis-open.org/csaf/csaf/v2.1/csd01/csaf-v2.1-csd01.html#conformance-clause-6-csaf-content-management-system).
The following functions are covered so far:

- option to suggest an ID (`dl_vuln_id`) for a vulnerability based on the
  given configuration (see [Vulnerability ID Suggestion](#vulnerability-id-suggestion))
- option to automatically assign the suggested `dl_vuln_id`, switched by
  `csaf.vulnid.autoassign` (default: on; done by the frontend, see
  [Vulnerability ID Suggestion](#vulnerability-id-suggestion))
- support the creation of `$.document.involvement` by tracking the relationship
  between vulnerabilities and actions (done by the editor, see
  [Involvement Tracking](#involvement-tracking))

Additional features and requirements are:

- Provide workflow functionality for the CSAF documents with states like
  `Draft`, `Review`,`Approved` and `Published`
- Provide an API where the user can download prefilled documents as a starting
    point for new documents
- CSAF documents should be persisted as JSON documents in a database that can
  filter on their content (PostgreSQL with `jsonb`)
- All actions may only be performed by authenticated and authorized users
  - Only authorized documents may be displayed to a user
- Therefore, an open source user management like Keycloak should be used,
  that allows a simple integration of an existing rights management systems
  such as LDAP
- The required roles and groups must be created automatically during installation
- Each change in a document has to be traceable (Audit trail).

### Quality Goals

| Quality Category | Description                                                                             |
|------------------|-----------------------------------------------------------------------------------------|
| Security         | web applications should minimize the OWASP Top 10 risks                                 |
| Security         | only authorized users can interact with the server                                      |
| Correctness      | only valid CSAF documents can be published                                              |
| Correctness      | the code coverage has to be at least 95%                                                |
| Maintainability  | particular attention has to be paid to the maintainability in design and implementation |

### Stakeholders

| Name                                               | Expectations                                               |
|----------------------------------------------------|------------------------------------------------------------|
| tschmidtb51                                        | Provides knowledge and insight into the CSAF specification |
| mfd2007                                            | Provides knowledge and insight into the CSAF specification |
| [eXXcellent solutions GmbH](https://exxcellent.de) | Develops the application                                   |

## 2 Constraints

### Technical Constraints

|     | Constraint                   | Description                                                                                                                                                                                  |
|-----|------------------------------|----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| TC1 | Implementation in Java       | Code should be implemented in a common and secure programming language. Therefore Java 17 is used as language for the project.                                                               |
| TC2 | Rest API                     | The API should be language and framework agnostic, however. It should be possible that clients can be implemented using various frameworks and languages.                                    |
| TC3 | OS independent development   | It should be possible to compile and run this application on all major operating systems (Linux, Mac and Windows).                                                                           |
| TC4 | JSON document storage        | CSAF documents shall be stored as JSON documents. PostgreSQL with `jsonb` is used (formerly Apache CouchDB, see [couchdb-to-postgres-migration.md](couchdb-to-postgres-migration.md)).      |
| TC5 | Deployable to a Linux server | The target platform for deployment is Linux. There must be documentation available on how to deploy and run the application. Docker is not strictly required but should be provided as well. |

### Organizational Constraints

|     | Constraint       | Description                                                                                                                                           |
|-----|------------------|-------------------------------------------------------------------------------------------------------------------------------------------------------|
| OC1 | Time schedule    | The application should be finished until November 2022                                                                                                |
| OC2 | IDE independence | No special IDE should be required. Use whatever fits your workflow. The repository should therefore not contain any IDE specific configuration files. |
| OC3 | Testing          | Provide tests to ensure functional correctness. At least 95% test coverage is required.                                                               |
| OC4 | Licensing        | The software must be available under the [Apache License 2.0](https://www.apache.org/licenses/LICENSE-2.0).                                           |

### Conventions

|     | Constraint                 | Description                                                                                                                                                                       |
|-----|----------------------------|-----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| C1  | Architecture documentation | Provide architecture documentation by using the [arc42](https://arc42.org/) method.                                                                                               |
| C2  | Coding conventions         | This project is using the [oracle coding conventions](https://www.oracle.com/java/technologies/javase/codeconventions-introduction.html)                                          |
| C3  | Language                   | The language used throughout the project is american English. (code comments, documentation, ...)                                                                                 |
| C4  | Git commit conventions     | [Conventional Commits](https://www.conventionalcommits.org/en/v1.0.0/) are used for commit messages. GitHub issues shall be referenced in commit messages where applicable.       |
| C5  | License                    | The following licenses are considered compatible with the Apache License 2.0: MIT, BSD                                                                                            |
| C6  | Markdown Lint              | Markdown files should be checked with Markdown-lint. This should be done in Github Actions                                                                                        |
| C7  | Eslint                     | Javascript files should be checked with Eslint. This should be done in Github Actions                                                                                             |
| C7  | Code Reviews               | A pull request has to be reviewed by another developer before it is merged to the main branch                                                                                     |
| C8  | Code coverage              | The Test coverage has to be of at least 95%                                                                                                                                       |
| C9  | Static analysis            | SpotBugs is used for static analysis of bugs in the java code                                                                                                                     |

## 3 Context & Scope

### Business Context

![Business Context](business-context.drawio.png)

There could be an editor application like the
[secvisogram](https://github.com/secvisogram/secvisogram/) react application
but also every other external system that is able to access a REST API.

The client uses the system to add, edit, delete and review CSAF documents.
It should be possible for the editor to export CSAF documents to Markdown,
HTML or PDF.
The client could add comments to the whole CSAF document or parts of it.
Comments could be answered by other editors.
All changes to documents are tracked by the system.

#### Roles

The Client could have the following roles.
Inherited rights are done be the user management.
A user with the role 'Editor' for Example has always also the role 'Author'.

##### Role: Registered

- is allowed to list and view all CSAF documents in `Published` status

##### Role: Author

- inherits the rights of the "Registered" role
- may list and view own (created by the user) CSAF documents in every workflow state
- may edit and delete own (created by the user) CSAF documents in
  workflow state `Draft`
- may create comments, view and reply to comments on own (created by the user)
  CSAF documents  in the workflow
  states `Draft`, `Review` and `Approved`
- may create new CSAF documents
- may change the status of own (created by the user) CSAF documents
  from `Draft` to `Review`
- may change the workflow state of own (created by the user)
  CSAF documents from `Approved` to `RfPublication`
- may change the workflow state of own (created by the user)
  CSAF documents from `Published` to `Draft` by creating a new version of
  the CSAF document
- may view the status of own CSAF documents

##### Role: Editor

- inherits the rights of the "Author" role
- may list and view all CSAF documents in every workflow state
- may edit and delete all CSAF documents in workflow state `Draft`
- may create comments, view and reply to comments on all CSAF
  documents in the workflow
  states `Draft`, `Review` and `Approved`
- may change the status of all CSAF documents from `Draft` to `Review`
- may change the workflow state of all CSAF documents from `Approved` to
  `RfPublication`
- may change the workflow state of all CSAF documents from `Published` to
  `Draft` by creating
  a new version of the CSAF document
- may view the status of all CSAF documents

##### Role: Publisher

- inherits the rights of the "Editor" role
- may list and view all CSAF documents in `Approved` status
- may change the workflow state of all CSAF documents from `RfPublication` to `Published`
- may change the workflow state of all CSAF documents from `Approved` to `Draft`
- may change the workflow state of all CSAF documents from `Review` to `Draft`
- may change the workflow state of CSAF documents **not created by the user**
  from `Review` to `Approved`
- may change the workflow state of own (created by the user) CSAF documents
  from `Review` to `Approved`
  only when `csaf.workflow.allow-own-documents-approved=true` (default: `false`)

##### Role: Reviewer

- inherits the rights of the "Registered" role
- may list and view all CSAF documents in the status `Review` and not created by
  the user
- May view, reply to and create comments on CSAF documents
- may change the status from `Review` to `Draft` (including own advisories)
- may change the status of CSAF documents **not created by the user**
  from `Review` to `Approved`
- may change the status of own (created by the user) CSAF documents
  from `Review` to `Approved`
  only when `csaf.workflow.allow-own-documents-approved=true` (default: `false`)

##### Role: Auditor

- can list and view all CSAF documents
- can list and view all versions of CSAF documents
- can list and view all comments and replies to CSAF documents
- can list and view all status changes to CSAF documents
- may list and view the audit trail for all CSAF documents.

##### Role:  Manager

- inherits the rights of the "Publisher" role
- may delete all advisories (regardless of status).
- may perform user management (including changing the ownership of CSAF documents)
  up to and including the "Publisher" role

##### Role:  Administrator

- may create users, roles
- may configure settings
- may change the template
- may perform user management (including change of ownership of CSAF documents)
  for all roles

#### Workflow States

The CSAF document could have one of the following workflow states:

- `Draft`
- `Review`
- `Approved`
- `RfPublication`
- `Published`

#### Audit Trail recording

An audit trail shall be maintained for each CSAF document. The audit trail
records who made which changes to the CSAF document and when.
This includes creation, editing, status changes, comments and responses to
them, and info on which user performed the action.

#### Comments

There must be the option to post comments for a CSAF document. A comment
must contain at least the user who created the comment, the time and a free
text. A comment can be general to the CSAF document or refer to a line or area
of a CSAF document. There must be a possibility to reply to the comment.

#### Export

There must be transformations available to export the CSAF document to the
following formats: HTML, PDF amd Markdown. These allow the user to convert the
CSAF document into different formats. As a configuration option at least, the
company logo is available and a template. The Contractor must create a template.
It must be possible to adapt a template as required.
Detailed documentation is required for this purpose.

#### Validation of CSAF Documents

The CSAF validator service shall be used to validate CSAF documents.
Further details on this is supplied in the documentation of the
[csaf-validator-service](https://github.com/secvisogram/csaf-validator-service)
which provides an interface for the
[csaf-validator-lib](https://github.com/secvisogram/csaf-validator-lib).

## 4 Solutions Strategy

The Backend should be accessible from a wide range of clients implemented in
different technologies.

Therefor, the Representational state transfer (**REST**) over **HTTP** is used
as architectural style. HTTP is supported in nearly every language.
For the Request Payload **JSON** is used, because it is also available on
a wide range of platforms.

**Java** is used as implementation language because it is one of the most
widespread programming languages, and it is well known to the developers.

[Spring Boot](https://spring.io/projects/spring-boot) is used as application
framework, because it supports REST and JSON out-of-the-box. It is well
documented, widely spread and integrates many other frameworks.

### Persistent storage

As persistent storage the open-source relational database
[PostgreSQL](https://www.postgresql.org/) is used. The CSAF document is kept as
one JSON value, because its structure is defined by an external specification
and varies considerably between documents. The table `advisories` stores it
twice:

- `csaf` (`text`) holds the document exactly as the backend wrote it. It is the
  source of truth and the only column the application reads and writes. It is
  needed because `jsonb` does not preserve the order of the keys of a JSON
  object (it sorts them), so a document read back from `jsonb` would differ
  from the stored one. The text column keeps the document unchanged.
- `csaf_jsonb` (`jsonb`) holds the same document in a form the database can
  search. A trigger sets it from `csaf` on every write (invalid JSON is
  rejected by the cast). The application never reads it; all search and list
  columns are generated from it.

Advisories, comments,
audit trail entries and counters are normalized into tables, so that multi-step
writes (e.g. an advisory update, its audit trail entry and its version snapshot)
are transactional. The schema is managed by Flyway migrations
(`src/main/resources/db/migration`); Hibernate only validates it.

Values that are used for listing, filtering and sorting are stored in columns
that are generated from the CSAF document by the database (see
[Search](#search-api-v2)). The backend originally used Apache CouchDB; the
reasons and the data migration are described in
[couchdb-to-postgres-migration.md](couchdb-to-postgres-migration.md).

### Authorization, User management

Keycloak and the OAuth2-Proxy are used for authentication and authorization.
Keycloak uses an external system like LDAP for the user management.
It is possible to integrate other sources for the user management.

### Export with Mustache

For the export of documents we use [Mustache](https://mustache.github.io/).
Mustache is a template-based language available in many programming languages.
It is planned to use one template for all export types to minimize the
maintenance effort and to avoid inconsistencies.

### Audit trail

For the audit trail, only the changes between versions of a CSAF document are
logged.  We use [JSON Patch](https://datatracker.ietf.org/doc/html/rfc6902) to
track differences between JSON documents.

## 5 Building Block View

![data model](BSISecvisogramArchitecture.drawio.svg)

### Components

- In the **PostgreSQL** database all CSAF advisories and additional data like
  the audit trail are persisted
- The **CSAF-Validator** is a NodeJs application that provides the "CSAF extended
  validator" as REST-Service
- The **CSAF-Backend** is a Spring Boot Application that provides the REST-Services
  for the functions for the CSAF management system
- The **CSAF-Backend** uses PostgreSQL to persist and read the CSAF advisories
  and the additional data
- The **CSAF-Backend** uses the CSAF-Validator to validate CSAF advisories
- The Secvisogram **React Application** is hosted on a nginx Webserver that
  provides the static data for the React Client
- The **Authentication Proxy** is an OAuth2-Proxy that handles all requests that
  need authentication
- The **Keycloak-Authentication** is a Keycloak server that is responsible for
  authenticating users
- The **Keycloak-Authentication** uses the **User Management** to retrieve
  information about users and roles
- The **User Management** provides user information to the Keycloak server
- The **React Client** is a Single Page Application that runs in the browser
  It uses the **CSAF-Backend** to save and retrieve CSAF advisories
  It uses the **CSAF-Validator** to validate CSAF advisories

### Integration keycloak

- Keycloak is used as Oauth2-Proxy that serves as a proxy to the backend for
  all Request that need authentication
- The CSAF-Backend and the CSAF-Validator don’t have to implement the necessary
  OAuth flows and therefore don’t need to manage the access tokens.
- The Oauth2-Proxy uses Keycloak to get the authentication Information
- Keycloak gets the user and role information from LDAP
- User management is done in LDAP, Keycloak handles the login
- Information about the logged-in user and his role are provided to the
  CSAF-Backend by JSON Web Tokens (JWT)

### REST API Calls

REST API: <https://secvisogram.github.io/csaf-cms-backend/>

On saving a document its version may change. Thus after changing a document,
it must be reloaded on the client side.
The version to be set depends on the change in the document the current workflow
state, respectively the current version of the document.

## 6 Runtime View

### Creation of the audit trail when editing the Advirory

The picture below depicts the access to the Rest backend and the objects that
are created in the database. Each time the document is modified, an audit trail
entry is created. This also happens when the workflow state is changed.

![data model](WokflowAdvisory.drawio.svg)

### Create Comments

The comments are generated independently of the CSAF document.
A comment may reference a specific part or piece of information of the CSAF
document via a `nodeId`.
As there are no such unique identifiers for objects in the CSAF JSON tree,
these must be added by the client.

![comment workflow](WorkflowComments.drawio.svg)

## 7. Deployment View

## 8 Concepts

### Datamodel

At the current state a CSAF document will be saved as one row of the table
`advisories` (the document itself as text in `csaf`, plus a `jsonb` copy for
searching). This row will also contain
the owner as well as the workflow status. Other relevant information like
comments or the audit trail will be stored separately in their own tables
(`comments`, `audit_trail_documents`, `audit_trail_workflows`,
`audit_trail_comments`; version snapshots in `advisory_versions`).
In order to allow referencing a specific part of the document (e.g. by comments),
additional node IDs must be added by the client.

![data model](datamodel.drawio.svg)

#### AdvisoryInformation

Holds the current version of a CSAF advisory

| Field            | Description                                                    |
|------------------|----------------------------------------------------------------|
| `advisoryId`     | unique ID of the advisory                                      |
| `docVersion`     | the current version string of the advisory                     |
| `publishingDate` | from this date, the state `Published` is valid                 |
| `workflowState`  | the workflow state of the advisory                             |
| `owner`          | the current owner of the advisory                              |
| `publicationDate`| optionally time at which the the publication should take place |
| `csafDocument`   | the CSAF document in JSON format with additional node ids      |

#### AdvisoryVersion

Holds the version history of a CSAF advisory

| Field          | Description                        |
|----------------|------------------------------------|
| `docVersion`   | the version string of the advisory |
| `csafDocument` | the CSAF document in JSON format   |

#### WorkflowState

The workflow state of the advisory.  
Possible values:

- `Draft`
- `Review`
- `Approved`
- `RfPublication`
- `Published`

The workflow state is not part of the CSAF document.

The CSAF document also holds a state in: `/documents/tracking/status`.
This field has the enum values: `draft`, `final`, `interim` which are not
sufficient to represent the full workflow.

#### Comment

Hold all comments and answers to a CSAF Advisory.

| Field         | Description                                                                                                                                                                                                        |
|---------------|--------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| `commentId`   | The unique ID of the comment                                                                                                                                                                                       |
| `docVersion`  | Reference to the version of the CSAF AdvisoryInformation                                                                                                                                                           |
| `changedBy`   | User that created/last changed the comment                                                                                                                                                                         |
| `changedAt`   | Timestamp when the comment was created/last changed                                                                                                                                                                |
| `fieldName`   | `null` if this comment belongs to a object node (also the case for the whole object), otherwise this contains the JSON path to the leaf node it refers to (e.g. `name` for a comment on `document.publisher.name`) |
| `commentText` | The text of the comment as string with CR/LF                                                                                                                                                                       |
| `nodeId`      | The ID of the object inside the CSAF JSON tree this comment refers to. The ID of the corresponding object if this comment belongs to a non-object node, see `fieldName`                                            |
| `answers`     | List of answers to the comment                                                                                                                                                                                     |

A comment can reference either a document as a whole, a specific object or value
in the document. Since the CSAF standard has no concept for unique identifiers
inside the document we need to persist this relation somehow.
This is achieved by adding identifiers to each object. See the example below.
To allow concurrent modification of the document and adding comments in
parallel, the generation of IDs is outsourced to the client.
These IDs need to be removed before sending the document to the validator
service or exporting it.

When the comment belongs to a dedicated field and not the whole object,
the `fieldName` in the objects is used to specify the concrete value.

**Example:**

```json
{
  "$nodeId": "f3194f0c-a036-4999-9e42-5e442fb6474f",
  "document": {
    "uuid": "7fccdb6c-802a-457e-bf71-9655eb8694fb",
    "category": "generic_csaf",
    "csaf_version": "2.0",
    "publisher": {
      "$nodeId": "563b81e0-8cec-4080-971c-e8b96d3c7d2b",
      "category": "coordinator",
      "name": "exccellent",
      "namespace": "https://exccellent.de"
    },
    "title": "TestRSc",
    "tracking": {
      "$nodeId": "b5c2de93-d915-4434-946d-cc29acf6ad98",
      "current_release_date": "2022-01-11T11:00:00.000Z",
      "id": "exxcellent-2021AB123",
      "initial_release_date": "2022-01-12T11:00:00.000Z",
      "revision_history": [
        {
          "$nodeId": "bfe7f3ea-5cfb-4be2-9205-e072de456f72",
          "date": "2022-01-12T11:00:00.000Z",
          "number": "0.0.1",
          "summary": "Test rsvSummary"
        },
        {
          "$nodeId": "b4ed0282-f51d-4d7a-91f6-ba7ea9f34638",
          "date": "2022-01-12T11:00:00.000Z",
          "number": "0.0.1",
          "summary": "Test rsvSummary"
        }
      ],
      "status": "draft",
      "version": "0.0.1",
      "generator": {
        "$nodeId": "f20ac652-fa60-4251-8724-c17dadfedd6f",
        "date": "2022-01-11T04:07:27.246Z",
        "engine": {
          "$nodeId": "92620a71-8e34-486e-9519-9e7395ccc6d1",
          "version": "1.10.0",
          "name": "Secvisogram"
        }
      }
    },
    "acknowledgments": [
      {
        "$nodeId": "be3c3867-763a-420f-b3b7-14cca728c9ae",
        "names": [
          "Alice",
          "Bob"
        ],
        "organization": "exxcellent contribute",
        "summary": "Summary 1234",
        "urls": [
          "https://exccellent.de",
          "https://github.com/secvisogram/csaf-cms-backend"
        ]
      }
    ]
  }
}
```

#### Audit Trail

In the audit trail all changes to a CSAF advisory, to comments as well as
workflow changes are recorded.

There are 3 Types of changes: document change, comment change and workflow
change. They all have the same superclass `AuditTrailEntry`

#### Audit Trail Entry

Superclass of all changes

| Field        | Description                                              |
|--------------|----------------------------------------------------------|
| `advisoryId` | Reference to the ID of the CSAF AdvisoryInformation      |
| `docVersion` | Reference to the version of the CSAF AdvisoryInformation |
| `user`       | User that has done the change                            |
| `createdAt`  | Timestamp when the entries has been created              |

#### Document Change

| Field           | Description                                                                                   |
|-----------------|-----------------------------------------------------------------------------------------------|
| `diff`          | the changes to the previous version in JsonPatch Format ([JSON Patch](http://jsonpatch.com/)) |
| `oldDocVersion` | reference to the old version of the CSAF `AdvisoryInformation`                                |
| `changeType`    | `created` or `updated`                                                                        |

#### Workflow Change

Logs the change of the workflow state of the CSAF Advisory

| Field      | Description                                 |
|------------|---------------------------------------------|
| `oldState` | the old workflow state of the CSAF document |
| `newState` | the new workflow state of the CSAF document |

#### Comment change

Logs changes in comments or answers

| Field        | Description                               |
|--------------|-------------------------------------------|
| `diff`       | the changed text in the comment or answer |
| `commentId`  | reference to the ID of the comment        |
| `changeType` | `created` or `updated`                    |

### Search (API v2)

`GET /api/v2/advisories` returns one page of the advisories the user may see
(parameters `expression`, `sort`, `page`, `size`). It replaces the unpaged
`GET /api/v1/advisories` for clients that need filtering and sorting on large
data sets. Details of the parameters are in the OpenAPI description.

Paging, sorting and filtering run in the database (`LIMIT`/`OFFSET`,
`ORDER BY`, `WHERE`) for performance. v1 returns all authorized advisories, so
every request reads and transfers all of them, and the cost grows with the
data set. v2 reads and transfers only the requested page, and the list queries
select only the scalar list columns, not the large `csaf` document. `size=-1`
returns all entries at once, like v1.

#### Filter expression

The `expression` is the same JSON filter as in v1: an `Operator` (`selector`,
`operatorType`, `value`, `valueType`) or a combination of such conditions with
`And`/`Or`. Operators: `Equal`, `NotEqual`, `Greater`, `GreaterOrEqual`, `Less`,
`LessOrEqual` and `ContainsIgnoreCase`. The visibility of advisories for the
user's roles is added to the same SQL statement.

The difference to v1: v1 compiles every selector to a JSON path on the CSAF
document (`jsonb_path_exists`), which reads every document and is slow on large
data sets. v2 accepts **only selectors that are backed by a column**; any other
selector is rejected with `400`. v1 stays unchanged.

#### Searchable fields

| Group           | Selectors                                                                                                                                                                                                      |
|-----------------|----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| Workflow        | `owner`, `workflowState`, `lastUpdated`, `lastUpdatedBy`, `createdAt`                                                                                                                                          |
| Document        | `csaf.document.` + `tracking.id`, `title`, `category`, `csaf_version`, `tracking.version`, `tracking.status`, `distribution.tlp.label`, `publisher.name`, `tracking.current_release_date`, `tracking.initial_release_date` |
| Lists           | `csaf.document.tracking.aliases`, `csaf.vulnerabilities.cve`, `csaf.vulnerabilities.ids.text` (an advisory matches if any element matches)                                                                     |
| Numbers         | `cvssV2Score`, `cvssV3Score`, `cvssV4Score` (highest base score of all vulnerabilities, CSAF 2.0 `scores` or 2.1 `metrics`), `critical` (v4, else v3, else v2), `revisionHistoryLength`; `valueType` `Decimal` |
| Product tree    | `csaf.product_tree.` + `product_id`, `product_name`, `cpe`, `purl`, `serial_number`, `model_number`, `sku`, `sbom_url`, `hash_filename`, `hash_value`, `group_id`, `branch_name`, `vendor`, `branch_product_name`, `branch_product_version` |

Date-times are ISO-8601 with offset and compared as instants. An advisory
without a value (e.g. without CVSS score) never matches a filter on it.
`sort` accepts the workflow, document and number fields above (default
`lastUpdated,desc`; empty values sort last).

#### Product tree

The `product_tree` is optional and its `branches` are recursive; a product is
in `branches[].product`, `full_product_names[]` or `product_paths[]` (CSAF 2.0:
`relationships[]`). A fixed JSON path can therefore not reach every product,
and a `**` path cannot use an index. The product tree selectors are thus **flat
names, not paths into the tree**: each one stands for the values at any depth
and in all three places, e.g. `product_name` is the name of a product (not of a
branch), `branch_name` the names of all branches, and `vendor`,
`branch_product_name`, `branch_product_version` the branch names of that
category. CSAF 2.0 and 2.1 are both covered (`purl` / `purls[]`). Not
searchable: `x_generic_uris`, `x_extensions`, the hash algorithm.

Example, all advisories that contain the serial number `12345`:

```json
{ "type": "Operator", "selector": ["csaf", "product_tree", "serial_number"],
  "value": "12345", "valueType": "Text", "operatorType": "Equal" }
```

#### Implementation

- Flyway migration `V1` and `V2__product_tree_search.sql` add the search
  fields as `GENERATED ALWAYS ... STORED` columns of `advisories`, computed
  from the `jsonb` copy of the document. The database keeps them consistent for
  every write (application, import, SQL), so no Java preprocessing or backfill
  is needed. List values are `text[]` columns, the product tree values are
  filled with `lax` JSON paths (`**` for any depth) and de-duplicated.
- Each `text[]` column has a GIN index. `Equal` compiles to
  `column @> ARRAY[value]` and uses the index (measured: 0.07 ms instead of
  250 ms for a sequential scan with 30,000 advisories). The other operators
  (`ContainsIgnoreCase`, comparisons, `NotEqual`) work on the unnested array
  and do not use an index.
- `CsafSelectorColumn` maps selector to column;
  `StrictSqlExpressionCompiler` (v2) compiles only mapped selectors,
  `LenientSqlExpressionCompiler` (v1) compiles every selector to a JSON path.
  All values are bound parameters.

#### Limitations

- Each condition is evaluated on its own: `product_id = A AND product_name = B`
  also matches an advisory in which A and B are different products. Matching
  several properties of one product would need grouped filters or a table with
  one row per product.
- Every generated column is recomputed on every update of an advisory, and each
  GIN index is maintained on every write. For the largest advisory in the
  development data (59 MB) the product tree columns add about 35 to 45 % to the
  database time of a save.
- Adding the columns rewrites the table once (about 4 minutes of extraction for
  30,000 advisories, plus table write and index build). To be re-measured on
  production data before release.

### Exports

### Export Templates

CSAF document exporters to the formats HTML, PDF and Markdown have to be
available. To export a document a [Mustache](https://mustache.github.io/) html
template is used. This provides the document structure and can be further
converted into PDF or Markdown if needed. This also reduces maintenance work
since only one template has to be maintained. The template itself is stored as
a file on the server and can be modified without a re-deployment of the backend
application. An image containing a company logo can also be stored together with
the export template. It will be rendered on the first page of the document when
exporting.

#### Example: Generation of HTML with Mustache

##### Mustache Template

```html
<div class="starter-template">
    {{#document}}
        <h1>{{title}}</h1>
        <h3>{{category}}</h3>
        <h3>{{csaf_version}}</h3>
        {{#acknowledgments}}
            <h4>{{organization}}</h4>
            <div>{{summary}}</div>
            {{#urls}}
                <a>{{this}}</a>
            {{/urls}}
        {{/acknowledgments}}
    {{/document}}
</div>
```

##### CSAF Document

```json
{
  "document": {
    "category": "generic_csaf",
    "csaf_version": "2.0",
    "publisher": {
    "category": "coordinator",
    "name": "exccellent",
    "namespace": "https://exccellent.de"
  },
  "title": "TestRSc",
  "tracking": {
  },
  "acknowledgments": [
    {
      "names": [],
      "organization": "exxcellent contribute",
      "summary": "Summary 1234",
      "urls": [
        "https://exccellent.de",
        "https:/heise.de"
      ]
    }
  ]
  }
}
```

##### Generated result

```html
<div class="container">
  <div class="starter-template">
        <h1>TestRSc</h1>
        <h3>generic_csaf</h3>
        <h3>2.0</h3>
            <h4>exxcellent contribute</h4>
            <div>Summary 1234</div>
                <a>https://exccellent.de/</a>
                <a>https:/heise.de/</a>
  </div>
</div>
```

### Document Templates

A user of this system should be able to download prefilled CSAF documents as
templates for new CSAF documents. This first implementation will use a folder
to store all available templates. All JSON documents in this folder will be
available as a template. An API will list all available templates to the user.

### Frontend Configuration

The frontend (csaf-cms-frontend and, through it, the Secvisogram editor) has to
behave according to settings that are owned by the backend, e.g. the format of
vulnerability IDs. It must not duplicate these settings.

Decision:

- The backend provides **one** endpoint, `GET /api/v1/configuration`, that
  returns all backend settings relevant for the frontend, grouped by topic
  (currently `vulnId`). `GET /api/v1/about` keeps returning only the version.
- The response is an explicit **allowlist** (`FrontendConfigurationResponse`).
  The internal configuration is never serialized directly. A setting is only
  added if
  1. the frontend changes its UI or validation depending on it,
  2. it is neither a secret nor an infrastructure detail (database, OIDC,
     auto-publish, validator URL, paths) and
  3. it may be seen by every authenticated user.
- The values are validated in the backend. The endpoint returns the effective
  values, so the frontend never has to handle invalid configuration.
- New settings extend the response in a backward compatible way (new fields or
  groups).
- [Involvement Tracking](#involvement-tracking) has no setting and is not part
  of the response.

### Vulnerability ID Suggestion

CSAF 2.1 Conformance Clause 6 requires an "option to suggest an ID for a
vulnerability based on the given configuration". The "ID for a vulnerability"
is the document-local vulnerability ID `dl_vuln_id`.

Rules from the specification:

- Format (3.1.5): `^VULN-[0-9A-Za-z._-]+$`, at least 6 characters,
  e.g. `VULN-0001`
- Uniqueness (3.2.4.6): the value has to be unique among all vulnerabilities
  **of the same document**.

Concept:

- The backend does not generate vulnerability IDs. The frontend (Secvisogram
  editor) suggests the ID; the backend only provides the configuration via the
  [frontend configuration](#frontend-configuration).
- The ID is `VULN-` + optional `<infix>-` + counter, e.g. `VULN-0001` or
  `VULN-CVE-2000-0001`. The counter is per document, so no global counter or
  additional persistence is needed.
- If `csaf.vulnid.autoassign` is `true`, the frontend assigns the suggested ID
  automatically (e.g. to new vulnerabilities) instead of only offering it. The
  backend still only delivers the value (`vulnId.autoassign`).

Configuration: an optional infix (default: none) and the number of counter
digits (default: 4, allowed: 1 to 18), set by `csaf.vulnid.infix`,
`csaf.vulnid.digits` and a switch `csaf.vulnid.autoassign` (boolean, default:
`true`) for the automatic assignment (allowed values and variables: see
[README](../README.md#vulnerability-ids)).

The ID suggested by the frontend is `VULN-` + (`<infix>-` if set) + counter.
With the allowed values it always matches `^VULN-[0-9A-Za-z._-]+$` and has at
least 6 characters (`VULN-` has 5 characters plus at least one digit), so the
configuration cannot break the validation against the schema.

- The backend validates the values at startup. An invalid value does not prevent
  the startup: it is logged as an error and replaced by the default.

### Involvement Tracking

CSAF 2.1 Conformance Clause 6 requires support for the creation of
`$.document.involvement` by tracking the relationship between vulnerabilities
and actions, so that the information in `involvement` stays correct when
vulnerability items are added.

Rules from the specification (3.2.2.6.1):

- The relationship is `vulnerabilities[].dl_vuln_id` ↔
  `document.involvement.actions[].dl_vuln_ids`.
- An action with `dl_vuln_ids` applies only to the named vulnerabilities. An
  action without `dl_vuln_ids` applies to all vulnerabilities.
- A vulnerability without `dl_vuln_id` cannot be named in any action.

Concept:

- The tracking only supports the author while editing. It is done by the
  Secvisogram editor and derived from the document content alone. The backend
  neither derives nor stores it, and there is no setting for it. The editor
  offers it for CSAF 2.1 documents in the form editor.
- Next to the `dl_vuln_id` of a vulnerability the editor offers
  - **no control**, if the vulnerability has no `dl_vuln_id` or an action
    explicitly names the ID in `dl_vuln_ids` (the condition of warning 6.2.57),
  - **"Add new action"**, if there are no actions,
  - **"Select action"**, if actions exist and none names the ID.

  An action without `dl_vuln_ids` covers all vulnerabilities, but does not hide
  the control.
- "Add new action" creates `involvement` if necessary and adds exactly one
  action with a generated `action_id` (`ACT-0001`, `ACT-0002`, ...) and the ID
  in `dl_vuln_ids`. The other fields are left to the author.
- "Select action" adds the ID to the `dl_vuln_ids` of the selected action only.
  If the action has no `dl_vuln_ids`, it covers the vulnerability already, so
  the `dl_vuln_id` is removed from the vulnerability instead and no action
  changes.
- A new action is incomplete: `involvement` requires `entities`, and an action
  requires `acting_entity_refs`, `category`, `date` and `status`. The document
  is invalid until the author has completed them, so the frontend does not
  allow saving it before.

Validation stays in `csaf-validator-lib` and is not changed: 6.1.65.1 (a
referenced ID does not exist), 6.2.57 (a defined ID is never referenced by an
action) and 6.3.26.1 (a vulnerability is not covered by any action). Renaming or
deleting a vulnerability does not update the actions; the validator tests
report the resulting inconsistency.

### Advisory Workflow

#### Versioning

##### Semantic versioning

![workflow](workflowSemanticVersioning.drawio.svg)

[CSAF semantic version](https://docs.oasis-open.org/csaf/csaf/v2.0/cs01/csaf-v2.0-cs01.html#31112-version-type---semantic-versioning)
`X` is the major version, `Y` is the minor version, and `Z` is the patch version.
Major version zero (`0.y.z`) is for initial development before the `initial_release_date`.
Version `1.0.0` defines the initial public release

A pre-release version is denoted by appending a hyphen and a number.
A pre-release version indicates that the version is unstable and might not
satisfy the intended compatibility requirements as denoted by its associated
normal version.

As it stands, we have three different logics, how version numbers are
assigned for intermediate states, i.e. stored documents between two "approvals":

1. initial version < 1:
   - each saved state gets a new version number
   - depending on the type of change made the last version before the first
     approval could be 0.832.12.

2. after the transition from approved → draft:
   - the "draft counter" is incremented by 1 and remains the same during the
     whole processing cycle until the next approval
   - In this case, the changes that are then made in the "draft" state should be
     traceable via a change of the draft counter's index
   - 1.0.0-1.0 becomes 1.0.0-1.1 with the first change in the draft state and
     increases with each further saved change up to 1.0.0-1.X

3. after the transition from published → draft, i.e. for a new version > 1.0.0:
   - It is checked what type of change was made compared to the last published
     version and major, minor, or patch version are incremented by 1 accordingly,
     however a higher level change resets the lower level change back to 0 and
     each level can be incremented by 1 at most
     → 1.0.0 can only become: 2.0.0, 1.1.0 or 1.0.1

   - The "draft counter" is added immediately when creating the new "draft"
     version (-1.0) and thereafter the draft index is incremented with each
     save (analogous to 2.)

For versions > 1.0.0

The "draft counter" is added immediately when creating the new "draft"
version (-1.0) and thereafter the draft index is incremented with each save
(analogous to 2.)

Regardless of the number of changes that theoretically led to the increase of
the version number on each level.
We would thus generate the potential new version number resulting from each
change each time we save.

##### Integer versioning

![workflow](workflowIntegerVersioning.drawio.svg)

[CSAF Integer Versioning](https://docs.oasis-open.org/csaf/csaf/v2.0/cs01/csaf-v2.0-cs01.html#31111-version-type---integer-versioning)

With integer versioning, the version number is always incremented only when a
new "draft" version is initially created (Predicted new version = target version).
Exception: Version 0, until the first time "approved".

##### Configuration

There should be a configuration that defines which type of versioning should be
taken for new documents.
For existing documents the type of versioning can NOT change during lifetime.
That is, once semantic versioning is chosen, it can not be changed afterwards.

##### current_release_date

When saving, it is always checked whether the `current_release_date` is in the
past. In this case the date is set
to the current date. In all other cases (date in the future) this remains.
This does not affect the "preassignment" of the `current_release_date` when
the status is set to `RfPublication`.

##### revision_history

The `tracking/revision_history` should be maintained in the backend

- Semantic Versioning

  - Pre 1.0.0
    - When saving (both new creation and "normal" saving) a summary and legacy
      version can be specified in a modal window.
    - The backend creates a new revision history element for each change.
      In this element the `date` is the current date, and the `summary`
      and the `legacy_version` are taken from of the modal window.
    - For status transitions, that also result in a change of the version
      number (e.g. `Review` → `Approved`, `Approved` → `Draft`), the backend also
      inserts a new element. A generic text is inserted as summary. e.g.:
      "Status changed from Review to Approved".
    - When the status changes to `Published`, all old Revision History elements
      are deleted. A new element is created
      with the default summary "Initial Publication". The text must be configurable.
  - Post 1.0.0
    - A new revision history element is created at `createNewVersion`.
    - The date of this element is set to the current date.
    - Succeeding edits will update this revision history element until the
      next publication.
      That is, the summary is updated by extending it and the date is raised
    - The summary can be customized by the user when
      saving in the modal window. The user can also set a
      "Legacy Version of the Revision" in the modal window.
    - Workflow status changes will not add text to the revision history element's
      summary.
    - In the Wizzard, the list of Revision History Items can no longer be
      edited. The fields are grayed out and the user gets a hint that he can
      only edit it when saving.
      To be able to edit a typo in the summary, we allow editing the summary
      of the last revision history item in the interface. This changes the
      document and saving is possible. In the modal window the summary of the
      last element is copied into the summary field. So here you can edit
      again. The same principle applies to the Legacy Version field.
      This means that old revision history elements are only editable via
      the JSON editor.

- Integer Versioning

  - Initially a revision history element is created. If an element with the
    current version number already exists, none is created. New elements are
    only created if the version number increases.
    Behavior analogous to Semantic Versioning.
  - Workflow state changes do not add text to the revision history summary.

When a new document is created on the server, any existing revision history
items are deleted, a new version number (matching the versioning scheme
configured on the server) is assigned, and an initial revision history item
is created.

#### Backend States

![state maschine](workflow-states.drawio.svg)

#### Advisory workflow description

- First, an initial advisory is created with workflow state set to `Draft`
- This advisory could be changed several times in state `Draft`. Depending on the
  type of change the version of the advisory is increased as patch or minor
  release.
- When all changes are done, the workflow state is set to `Review`
- After the review was successful the workflow state is set to `Approved` and the
  version is set to `1.0.0-1.0`
- This pre-release could be used to distribute the advisory to partners.
  (restricted use)
- The advisory could be set to the workflow state `Draft` to add feedback to
  the interim version
- In the state `Approved` the advisory could also set to workflow state `RfPublication`
  ("Request for Publication")
- In the end, the workflow state is set to `Published` and the version is set
  to `1.0.0`

##### Possible actions in every state

- `listCsafDocuments (GET advisories/)`
  - Read all documents for which the user is authorized
- `readCsafDocument (GET advisories/{id})`
  - Read single document
- `exportAdvisory (GET advisories/{advisoryId}/csaf)`
  - Export document to HTML,PDF,JSON
- `readTemplate (GET advisories/templates/{id})`
  - Read CSAF Document template
- `listAllTemplates (GET advisories/templates)`
  - List all possible CSAF Document templates in the system

##### Workflow Status: Not Created

The editor loads a template from the server and starts editing a new advisory.
Afterwards the new advisory is pushed to the server.

`Possible actions`

- `createCsafDocument  (POST advisories/)`
  - create new advisory in db
  - set version to 0.0.1
  - set workflow state of the advisory to `Draft`

#### Workflow State: Draft

The editor edits the advisory several times.

`Possible actions`

- `changeCsafDocument (PATCH advisories/{id})`
  - save changes in db
  - increase minor or patch version depending on changes
- `setWkfStateReview (PATCH advisories/{id}/workflowstate/Draft)`
  - set workflow state of the advisory to `Review`
- `deleteCsafDocument (DELETE advisories/{id})`
  - removes advisory from system
- _add and change comments and answers_
  - `listComments (GET advisories/{id}/comments/)`
  - `addComment (POST advisories/{id}/comments/)`
  - `addAnswer (POST advisories/{id}/comments/{commentId}/answer)`
  - `changeComment (PATCH advisories/{id}/comments/{commentId}/)`
  - `changeAnswer (PATCH advisories/{id}/comments/{commentId}/answer/{answerId})`,

#### Workflow State: Review

When the editor has finished editing the advisory the document is ready for review.
The Reviewer could approve the advisory or give the document back to the editor.
When the document is in workflow state `Approved` a pre-release version is created.

`Possible actions`

- `setWkfStateDraft (PATCH advisories/{id}/workflowstate/Draft)`
  - set workflow state of the advisory to `Draft`
- `setWkfStateApproved (PATCH advisories/{id}/workflowstate/Approved)`
  - set workflow state of the advisory to `Approved`
  - set version as described below
- _add and change comments and answers_
  - `listComments (GET advisories/{id}/comments/)`
  - `addComment (POST advisories/{id}/comments/)`
  - `addAnswer (POST advisories/{id}/comments/{commentId}/answer)`
  - `changeComment (PATCH advisories/{id}/comments/{commentId}/)`
  - `changeAnswer (PATCH advisories/{id}/comments/{commentId}/answer/{answerId})`,

A prerelease version number is assigned during the status transition to `Approved`.
If the previous version was `< 1.0.0`, the new version is `1.0.0-1`.
If the previous version was `>= 1.0.0`, a distinction is made between whether
the previous version was already a prerelease version or not.
If yes, the prerelease counter will be increased by `1`, if
not, the prerelease counter is set to `1`.

#### Workflow State: Approved

In the state `Approved` the Publisher has 2 options:

1. distribute the pre-release version of the advisory to partners
   and set the workflow state back to `Draft`
2. set the state of the advisory to `RfPublication`

`Possible actions`

- `setWkfStateDraft (PATCH advisories/{id}/workflowstate/Draft)`
  - change workflow state to `Draft`, set version to `1.0.0-x`
- `setWkfStateRfPublication (PATCH advisories/{id}/workflowstate/RfPublication)`
  - set workflow state of the advisory `RfPublication`
  - optionally set a time for when the publication should take place
- `createNewCsafDocumentVersion`
  - create new Version of the CSAF document
- _add and change comments and answers_
  - `listComments (GET advisories/{id}/comments/)`
  - `addComment (POST advisories/{id}/comments/)`
  - `addAnswer (POST advisories/{id}/comments/{commentId}/answer)`
  - `changeComment (PATCH advisories/{id}/comments/{commentId}/)`
  - `changeAnswer (PATCH advisories/{id}/comments/{commentId}/answer/{answerId})`,

#### Workflow State: RfPublication

`Possible actions`

- `publish` / `setWkfStatePublished (PATCH advisories/{id}/workflowstate/Published)`
  - change workflow state to `Published`
  - set version to `1.0.0`

#### Workflow Step: Published

`Possible actions`

- `createNewDocVersion` / `changeWorkflowStateDraft  (PATCH advisories/{id}/workflowstate/Draft)`
  - change workflow state to `Draft`
  - set version to `X.0.0` where `X` is the major version increased by `1`
- `createNewCsafDocumentVersion (PATCH advisories/{advisoryId}/createNewVersion)`
  - create new Version of the CSAF document

## 9 Design Decisions

### Add comments to CSAF document

#### Problem

It should be possible to add comments to the CSAF document. The comment could be
for the whole document or for a specific area in the document.
Since the CSAF standard has no concept for unique identifiers inside the
document such identifiers are added to each object node to persist this relation.

#### Decision

These missing unique identifiers are added to each object node in the CSAF JSON.
A comment then refers to such a node ID.
When the comment belongs to a dedicated field and not the whole object, the
fieldName in the objects is used to specify the concrete value.

#### Consequences

- The algorithm to add comments is very simple, they are just persisted as new
  documents in the database
- The CSAF document does not change when a comment is created
- The node IDs have to be removed before the CSAF document is validated
- The node IDs have to be removed / ignored when exporting the document
- The CSAF document with the uuid has to be saved before comments can be added.
- The rest client has to manage the IDs of the object nodes
- Deleting or changing the CSAF document may leave comments dangling
- It _should_ be checked if a document is affected by deletion or modification
  of a CSAF document
- It _should_ be validated that a node ID referenced by a comment exists in
  the CSAF document
- There _should_ be housekeeping to get rid of dangling comments

### Replace CouchDB by PostgreSQL

#### Problem with CouchDB

The Mango query language of CouchDB does not support joins or transactions.
Advisory, audit trail entry and version snapshot could not be written
atomically, and filtering and sorting large lists was limited.

#### Decision for PostgreSQL

PostgreSQL is used. The CSAF document stays one JSON value (stored as text and
as `jsonb` copy, see [Persistent storage](#persistent-storage)); everything that
is naturally relational is normalized. Filters are compiled to SQL. Values that
are searched or sorted by are generated columns with indexes (see
[Search](#search-api-v2)).

#### Consequences of PostgreSQL

- Multi-step writes are transactional.
- The schema must be changed by Flyway migrations; a released migration must not
  be edited.
- Existing CouchDB data is moved once with the external
  `cms-db-migration-tool`.
- Search fields for API v2 need a migration, a column and an index each.

## 10 Quality Requirements

### Coverage

Test coverage of 95% is verified by Jacoco during development and during build
in the github actions.

### Correctness of Markdown

The correctness of the markdown files is checked in the github actions during build.

### Static analysis of Java Files

SpotBugs is used for static analysis in the github actions during build.

### Code Reviews

A pull request has to be reviewed by another developer before it is merged to
the main branch

## 11 Risks and Technical Debts

### Size of large documents

Each CSAF document is stored as a single value in the database (twice: as text
in `csaf` and as `jsonb` in `csaf_jsonb`, both lz4 compressed, see
[Persistent storage](#persistent-storage)). The former CouchDB limit of 8 MB per
document no longer applies; the largest advisory in the development data is
59 MB. Such documents are expensive to save, because the generated search
columns are recomputed on every update (see [Search](#search-api-v2)). The save
time of large advisories should be measured after each new search column.

### Search conditions on one product

The filters of API v2 evaluate each condition on its own, so they cannot
require that several properties belong to the same product of the
`product_tree`. If this becomes necessary, a table with one row per product is
needed.

## 12 Glossary
