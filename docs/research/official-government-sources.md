# Official political, event and warning sources

Checked 20 December 2026 against official discovery pages and downloaded RSS XML.
Configured feeds returned RSS 2.0 with titled/linked items and offset-qualified
`pubDate` values. Sizes are decoded response sizes, within the collector's 256 KiB
limit. The existing Jackson `XmlMapper` and `RssFeed` model also parsed all seven
feeds, with nonempty titles/links and RFC 1123 offset dates for every checked item.
This is a point-in-time compatibility check, not an uptime guarantee.

## Configured sources

| Country | Institution / purpose | Feed | Items / bytes checked |
| --- | --- | --- | --- |
| Poland | UOKiK: regulatory decisions, consumer events and warnings | https://uokik.gov.pl/feed | 20 / 26,381 |
| Poland | IMGW-PIB: weather, hydrology and institutional updates | https://imgw.pl/feed/ | 10 / 153,429 |
| Italy | Government: political statements, decisions and official events | https://www.governo.it/feed/rss | 10 / 9,766 |
| Italy | Civil Protection: news | https://api.protezionecivile.it/default/dpcPortalGenerateRss?categoria=notizia | 100 / 51,948 |
| Italy | Civil Protection: press releases | https://api.protezionecivile.it/default/dpcPortalGenerateRss?categoria=comunicato_stampa | 100 / 47,506 |
| Italy | Civil Protection: criticality bulletins | https://api.protezionecivile.it/default/dpcPortalGenerateRss?categoria=bollettino_criticita | 2 / 907 |
| Italy | Civil Protection: weather vigilance bulletins | https://api.protezionecivile.it/default/dpcPortalGenerateRss?categoria=bollettino_vigilanza | 2 / 991 |

Discovery pages: [UOKiK RSS](https://uokik.gov.pl/rss),
[IMGW](https://imgw.pl/), [Governo Italiano](https://www.governo.it/it),
[Protezione Civile RSS](https://www.protezionecivile.gov.it/it/rss/).
All configured source coverage is national publisher coverage, not event geography.
`OFFICIAL` identifies an institution's own publication, not independently verified claims.

## Polish government and political coverage: next adapters

- [Prime Minister's office](https://www.gov.pl/web/premier): political developments,
  government decisions and CIR statements. Its checked landing page did not expose
  a usable RSS link. Add a deliberate source adapter after agreeing field/date mapping;
  do not register an HTML page as an RSS endpoint.
- [Sejm API](https://api.sejm.gov.pl/): official parliamentary proceedings, committee
  work, bills and interpellations. Use the documented JSON API in a separate adapter.
  The website's RSS directory presented a human-verification page and itself directs
  API clients to api.sejm.gov.pl; do not bypass that challenge.
- [RCB communications](https://www.gov.pl/web/rcb/komunikaty): public safety and crisis
  warnings. No usable first-party RSS was discovered on the checked page. A dedicated
  adapter must preserve issue time, affected area, validity, cancellation and source
  links. HTML date-only labels must not acquire an invented midnight or timezone.
- [NIK](https://www.nik.gov.pl/): official audits, public spending and governance.
  Its advertised RSS returned zero items during this check; keep it out of the
  enabled registry until useful item responses are verified.
- [PAP MediaRoom politics RSS](https://pap-mediaroom.pl/rss): distributes institutional
  press releases, including KPRM and RCB, alongside other issuers. The checked politics
  feed contained localized publication strings without an offset, and the general
  feed had the same issue. Do not invent a timezone or label every item as government
  reporting; keep both pending a source-specific mapping decision.

These additions provide source material. They do not generate a political assessment,
classify article topics, resolve event locations or implement a real story graph.
Retain independent coverage alongside official statements. Do not infer warning severity,
validity or an active incident from an institution's name or a publication timestamp.

## Publication window and remaining delivery

Show the last rolling seven days using RSS `pubDate` / provider publication time,
never collection time. Preserve raw timestamp strings. Older observations remain
stored for the planned History view. Current news and active warnings are different
views: agree expiry and cancellation rules before implementing active-alert status.
Italy's registry must be selected by the operator; no remote configuration is changed.
