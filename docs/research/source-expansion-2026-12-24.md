# Local source expansion — 24 December 2026

Only free RSS2 feeds with offset-bearing publication dates and two normally
accessible article samples were enabled. No account, payment, article scraping at
runtime, access-control workaround, or paid API was introduced. The review JSON
records feed bytes, item/date counts, sample URLs and accessibility observations;
it deliberately stores no article text. HTTP access and absent structured paywall
flags are point-in-time observations, not a publisher reuse licence or a promise
that every future article will be free.

Final feed URLs are configured directly: several advertised URLs redirect to a
publisher CDN, while the collector does not follow redirects. Original article
links, raw RSS descriptions and publisher attribution remain intact. Coverage is
collection context, never evidence of an incident's location.

## Enabled feeds

| Country | Source | Coverage | Publisher group / authority | Feed |
| --- | --- | --- | --- | --- |
| PL | Tuba Chorzowa | chorzow | Tuba Chorzowa | https://www.tubachorzowa.pl/rss/articles/pl |
| PL | Chorzowski.pl | chorzow | Media Operator | https://www.chorzowski.pl/najnowsze.xml |
| PL | Bytomski.pl | bytom | Media Operator | https://www.bytomski.pl/najnowsze.xml |
| PL | 24kato.pl | katowice | Media Operator | https://www.24kato.pl/najnowsze.xml |
| PL | TarnowskieGory.info | tarnowskie-gory | Media Operator | https://www.tarnowskiegory.info/najnowsze.xml |
| PL | Rybnik.com.pl | rybnik | TuPolska | https://www.rybnik.com.pl/feed,feed0.html |
| PL | Nowiny.pl | slaskie | Nowiny.pl | https://www.nowiny.pl/feed/ |
| PL | Gliwice – Glivice.pl | gliwice | Media Operator | https://www.glivice.pl/najnowsze.xml |
| PL | Nowiny Tyskie | tychy | Media Operator | https://www.nowinytyskie.pl/najnowsze.xml |
| PL | Zabrze News | zabrze | Media Operator | https://www.zabrzenews.pl/najnowsze.xml |
| PL | Rudzianin | ruda-slaska | Media Operator | https://www.rudzianin.pl/najnowsze.xml |
| PL | Radio Kraków | malopolskie | Radio Kraków | https://radiokrakow.pl/rss.xml |
| PL | Radio Kielce | swietokrzyskie | Radio Kielce | https://radiokielce.pl/feed/ |
| PL | Polskie Radio Białystok | podlaskie | Radio Białystok | https://www.radio.bialystok.pl/rss/ |
| PL | Polsat News | national | Polsat | https://www.polsatnews.pl/rss/wszystkie.xml |
| PL | RMF24 – fakty | national | RMF | https://www.rmf24.pl/fakty/feed |
| IT | CiaoComo | como | CiaoComo | https://cdn.ciaocomo.it/feed/ |
| IT | ComoZero | como | ComoZero | https://comozero.it/feed/ |
| IT | ErbaNotizie | erba | Resegone 3000 | https://www.erbanotizie.com/feed/ |
| IT | Lario News | lombardia | Lario News | https://www.larionews.com/feed |
| IT | VareseNews | varese | Varese web | https://www.varesenews.it/feed/ |
| IT | Lecco Notizie | lecco | Resegone 3000 | https://lecconotizie.com/feed/ |
| IT | Città della Spezia | la-spezia | Città della Spezia | https://cdn.cittadellaspezia.com/feed/ |
| IT | Lucca in Diretta | lucca | Lucca in Diretta | https://cdn.luccaindiretta.it/feed/ |
| IT | Siena News | siena | Siena News | https://sienanews.it/feed/ |
| IT | Basilicata24 | basilicata | Basilicata24 | https://cdn.basilicata24.it/feed/ |
| IT | Umbria24 | umbria | Umbria24 | https://www.umbria24.it/feed/ |
| IT | Umbria ON | terni | Umbria ON | https://www.umbriaon.it/feed/ |
| IT | Il Giunco | grosseto | Il Giunco | https://www.ilgiunco.net/feed/ |
| IT | BergamoNews | bergamo | BergamoNews | https://cdn.bergamonews.it/feed/ |
| IT | Comune di Ferrara – CronacaComune | ferrara | OFFICIAL | https://www.cronacacomune.it/feed/giorno-per-giorno/ |
| IT | Comune di Ferrara – allerte Protezione Civile | ferrara | OFFICIAL | https://www.cronacacomune.it/feedlabel/allerta-protezione-civile/ |
| IT | Regione Toscana – Toscana Notizie | toscana | OFFICIAL | https://www.toscana-notizie.it/archivio?p_p_id=com_liferay_asset_publisher_web_portlet_AssetPublisherPortlet_INSTANCE_Lyd2Is2gGDzu&p_p_lifecycle=2&p_p_state=normal&p_p_mode=view&p_p_resource_id=getRSS&p_p_cacheability=cacheLevelPage |
| IT | RaiNews – ultime notizie | national | Rai | https://www.rainews.it/rss/ultimora |

## Selection boundaries

- Media Operator city editions share a publisher and even some syndicated stories;
  count neither editions nor repeat observations as independent corroboration.
  Shared CMS/CDN infrastructure also does not establish editorial independence.
  Publisher groups in this review are research notes, not runtime ranking inputs.
- ANSA remains excluded as requested. Its RSS terms restrict website headline
  republication: https://www.ansa.it/sito/static/ansa_rss.html.
- Ślązag returned an item without an article link; it was deferred. Genova24 and
  IVG article samples returned 403; they were deferred without bypassing access.
- mojChorzow.pl and the attempted Tuscany emergency feed returned Atom, which the
  RSS2 adapter does not support. Empty feeds, HTML pages and failed URLs from
  discovery were not configured. Existing registries are retained; this review
  does not certify every article in every previously configured source.
- RaiNews provides a working `/rss/ultimora` RSS2 endpoint; earlier failed Rai URL
  guesses do not imply that all Rai feeds are unavailable.
- Ferrara's general and civil-protection feeds overlap intentionally. They do not
  establish separate evidence for ranking. Ferrara explicitly advertises its RSS
  for redistribution: https://www.cronacacomune.it/p/rss.html.
- Ferrara/Tuscany add official municipal/regional reporting, alongside national
  Governo and DPC sources. The DPC criticality/weather RSS feeds are already
  collected. Structured CAP warning ingestion remains a separate contract and
  lifecycle task; see [the bulletin research](civil-protection-bulletin.md).

Review file: [source-expansion-2026-12-24.json](source-expansion-2026-12-24.json).
No test suites were run; registry regression definitions were updated for the owner.
