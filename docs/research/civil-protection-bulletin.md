# Reading the DPC criticality bulletin without disk files

This is a researched extraction proposal, not an implemented alert-ingestion feature.
Official starting page:
https://mappe.protezionecivile.gov.it/en/risks-maps/criticality-bulletin/.
RSS source already configured:
https://api.protezionecivile.it/default/dpcPortalGenerateRss?categoria=bollettino_criticita.

## What the actual responses contain

The checked RSS has Italian and English items with title, issue time and bulletin-page
link; its `description` was empty. Do not rely on a description always containing the
bulletin. The page exposes an "XML Format" link whose target is a **ZIP archive** in
DPC's official repository, not a plain RSS/XML response:
https://github.com/pcm-dpc/DPC-Bollettini-Criticita-Idrogeologica-Idraulica.

On 20 December 2026, the current link ended in `files/xml/20261220_1428.zip`.
The archive was 6,552 bytes and contained:

- `BCR_testo_DCAT_AP_IT.xml`: RDF/DCAT catalogue metadata, 8,661 bytes. This is not
  the alert, and its embedded metadata date/URLs included an older catalogue example.
- `Cap_20261220_1428.xml`: 42,213-byte Common Alerting Protocol document with root
  `{urn:oasis:names:tc:emergency:cap:1.2}alert`. This is the structured bulletin.
- A README text file.

These response bodies were fetched and decompressed in memory for inspection.
No downloaded bulletin files were written to disk. The bytes still must travel
through HTTP; avoiding a browser download dialog does not avoid network transfer.
The dated filename changes, so do not hardcode the example archive URL as "latest".

## Suggested collector flow

1. Poll the existing free DPC RSS, retaining the original item and publication time.
2. Fetch the trusted bulletin page and discover its current XML archive link. The
   bilingual page may be shared by multiple RSS items; agree revision identity before
   implementing deduplication. Never blindly follow arbitrary links in RSS HTML.
3. Restrict retrieval to the known HTTPS DPC site and the exact `pcm-dpc` repository
   path, including any redirects. Use timeouts and a dedicated bounded HTTP body.
4. Fetch archive bytes with `WebClient.retrieve().bodyToMono(byte[].class)`. This is
   the same in-memory HTTP approach already used for RSS, not a filesystem download.
5. On a bounded elastic scheduler, wrap the bounded bytes in `ByteArrayInputStream`
   and `ZipInputStream`. Read only a `Cap_*.xml` entry and confirm its CAP namespace.
   Enforce archive, entry-count, expanded-size and nesting limits; do not extract files.
6. Parse the bounded CAP XML with external entities and DTD loading disabled. Model
   repeated `info`, `area` and `geocode` elements as lists. A generic XML tree that
   collapses repeated elements would lose hazard groups or affected zones.
7. Preserve the structured source fields in a separately agreed warning contract.
   Do not overwrite `rssItem.description` or silently modify the existing RawReport.

## Fields to retain

| CAP path | Meaning |
| --- | --- |
| `alert.identifier`, `sender`, `sent` | Bulletin identity, issuing organization and explicit-offset issue time |
| `alert.status`, `msgType`, optional `references` | Source lifecycle and revision/cancellation information when supplied |
| `alert.note` | National/regional qualifications, including references to regional bulletins |
| `info[]` | Separate hazard/validity groups; do not merge all groups into one highest severity |
| `info.event`, `category`, `responseType` | Official event/risk wording and response category |
| `info.severity`, `urgency`, `certainty` | Source CAP classifications, retained verbatim |
| `info.onset`, `expires` | Validity for this group, distinct from publication and collection time |
| `info.senderName`, `description` | Official issuer and source description |
| `info.area[].areaDesc` | Affected alert-zone name |
| `info.area[].geocode[]` | `valueName`/`value` pairs, such as `Zona di Allerta` / `Emil-D1` |

The inspected CAP used alert-zone geocodes and did not provide city-point coordinates.
These are not GeoNames IDs and must not be joined to city aliases as if they were.
A geographic warning overlay needs a versioned join to official alert-zone boundaries.
Do not substitute a region or city center and present it as an affected-area polygon.

## Decisions before implementation

Agree warning DTOs, source revision identity, update/cancellation handling, retention
and affected-area joins with the owner. CAP status and validity govern active-warning
presentation; the news publication window does not establish that an alert
is still active. Regional qualifications in `note` must remain visible. Missing
metadata, a missing archive or a parsing failure must never mean "no risk".

No new warning processor, classifier, revision policy, schema field or geographic
inference has been added by this source-expansion task.

## Implementation status — 24 December 2026

The four DPC news/press/criticality/weather RSS sources are implemented in the
registry. The linked ZIP/CAP transformation is not implemented: the existing
RawReport transports RSS items, whereas one CAP document can contain multiple
hazard groups, zone geometries and different validity intervals. Agree a warning
contract, source revisions/cancellations and official zone-boundary joins before
adding that processor. More RSS sources do not complete these responsibilities.
The current expansion adds Ferrara municipal civil-protection notices and Tuscany
regional reporting through the existing RSS adapter; neither is a CAP substitute.
