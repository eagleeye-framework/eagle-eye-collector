# Eagle Eye Collector

Country-configured collectors for Eagle Eye, a live feed of public reports.

The planned service will poll configured public sources and publish raw reports
to Kafka. The same application image will run with independent country settings,
starting with Poland and Italy:

- Poland: `eagle-eye.raw-reports.pl`
- Italy: `eagle-eye.raw-reports.it`

Messages will preserve source attribution, upstream content, collection time,
and country collection context. Collection context does not establish an event's
location or verify a claim. Provider request quotas remain shared when deployments
use the same provider account.

This repository currently contains documentation only. Service extraction,
configuration, source polling, Kafka publication, and tests are future work.
The existing Eagle Eye application remains responsible for stored history and
the feed API: https://github.com/eagleeye-framework/eagle-eye.
