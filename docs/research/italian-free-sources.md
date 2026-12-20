# Italian free news and official sources

Checked 20 December 2026. The owner requires both free RSS access and free-to-read
linked articles. No paid news API, subscription, account or access-control workaround
is used. The existing five institutional feeds remain; 26 additions bring the
Italian registry to 31 sources, with local/regional coverage across all 20 regions.
Coverage describes publishers, not resolved incident geography.

## Added feeds

All listed RSS responses parsed with the existing Jackson `XmlMapper`/`RssFeed`
records. Every checked item had a title, link and RFC 1123 publication timestamp
with an explicit offset. Two linked articles per added feed were fetched normally;
none of those samples required payment or reported an explicit structured paywall
flag. This is a point-in-time selection check, not a guarantee about future publisher
changes or a runtime paywall detector. Keep original article links and attribution.
The collector retains the RSS payload; it does not fetch full articles at runtime.

| Publisher / purpose | Scope | Feed | Items / bytes checked |
| --- | --- | --- | --- |
| Open | national | https://www.open.online/feed/ | 12 / 20,832 |
| Valigia Blu | national | https://www.valigiablu.it/feed/ | 10 / 368,608 |
| Today | national | https://www.today.it/rss | 25 / 37,533 |
| RomaToday | roma | https://www.romatoday.it/rss | 25 / 37,509 |
| MilanoToday | milano | https://www.milanotoday.it/rss | 25 / 35,912 |
| NapoliToday | napoli | https://www.napolitoday.it/rss | 25 / 34,720 |
| GenovaToday | genova | https://www.genovatoday.it/rss | 25 / 37,875 |
| TorinoToday | torino | https://www.torinotoday.it/rss | 25 / 36,244 |
| BolognaToday | bologna | https://www.bolognatoday.it/rss | 25 / 37,790 |
| FirenzeToday | firenze | https://www.firenzetoday.it/rss | 25 / 35,354 |
| VeneziaToday | venezia | https://www.veneziatoday.it/rss | 25 / 36,720 |
| TriestePrima | trieste | https://www.triesteprima.it/rss | 25 / 36,932 |
| BariToday | bari | https://www.baritoday.it/rss | 25 / 38,503 |
| PalermoToday | palermo | https://www.palermotoday.it/rss | 25 / 38,235 |
| CataniaToday | catania | https://www.cataniatoday.it/rss | 25 / 37,048 |
| PerugiaToday | perugia | https://www.perugiatoday.it/rss | 25 / 36,558 |
| AnconaToday | ancona | https://www.anconatoday.it/rss | 25 / 38,532 |
| TrentoToday | trento | https://www.trentotoday.it/rss | 25 / 34,456 |
| IlPescara | pescara | https://www.ilpescara.it/rss | 25 / 42,940 |
| AostaSera | valle-d-aosta | https://aostasera.it/feed/ | 50 / 135,932 |
| Potenza News | potenza | https://www.potenzanews.net/feed/ | 10 / 43,328 |
| Cosenza Channel | cosenza | https://www.cosenzachannel.it/sitemaps/cosenza/rss | 100 / 136,488 |
| SardiniaPost | sardegna | https://www.sardiniapost.it/feed/ | 10 / 57,050 |
| INGVterremoti – approfondimenti | national | https://ingvterremoti.com/feed/ | 5 / 84,555 |
| Molise Network | molise | https://www.molisenetwork.net/feed/ | 100 / 187,195 |
| isNews – Molise | molise | https://www.isnews.it/feed/ | 10 / 56,388 |

## Selection notes

- Open explicitly describes its publication as free and advertising-supported:
  https://www.open.online/chi-siamo/. Valigia Blu is a donation-supported independent
  outlet: https://www.valigiablu.it/. These add political reporting, fact-checking,
  public-interest analysis and civil-society coverage alongside official statements.
- Today and 16 Citynews city editions provide local news. They share a publisher;
  they are not 17 independent editorial perspectives. The remaining regional outlets
  add AostaSera, Potenza News, Cosenza Channel, SardiniaPost, Molise Network and isNews.
- INGVterremoti is an institutional scientific source, classified OFFICIAL like
  Governo and Protezione Civile. Other newsrooms remain UNOFFICIAL; this does not
  label truthfulness or resolve geographic claims.
- Il Sole 24 Ore, Domani, Internazionale and Il Fatto Quotidiano were not enabled
  because mixed/paywalled article access does not meet the owner's current scope.
- Il Post returned HTTP 403. Rai's candidate endpoints returned 404/HTML. No challenge
  or paywall was bypassed, and no broken endpoint was added.
- ANSA's published RSS conditions explicitly exclude web publication of its headlines:
  https://www.ansa.it/sito/static/ansa_rss.html. Keep it research-only unless separately
  authorized by the publisher; a free RSS URL alone does not meet this dashboard's use.
- Primonumero's discovered feed lacked a publication timezone. ISPRA returned RDF/RSS 1.0,
  and INGV's live earthquake stream uses Atom. These need explicit mappings; do not
  invent a timezone or register them as the current RSS 2.0 model.

## Runtime and operations

Valigia Blu's checked response was 368,608 bytes, above WebClient's default 256 KiB.
The RSS client now uses a bounded 1 MiB buffer. No unbounded body read, article crawl,
RSS-description replacement, Kafka schema change or automatic payment integration
is introduced. Sources remain sequential and source failures retain their existing
isolation. Both country registries are included by the Docker build and Maven resources.

Select `classpath:config/sources/it.json` in the Italy collector's host-only
`SPRING_APPLICATION_JSON`, preserving unrelated properties. RSS-only deployments
need collection enabled and Kafka; leave API search targets empty without provider
credentials. No server file, credential or collection default is changed here.

The DPC criticality source is already in the registry. Its RSS description was empty
during inspection. Structured warnings require the separate CAP mapping described in
[civil-protection-bulletin.md](civil-protection-bulletin.md).
