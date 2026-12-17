# Medication catalog

The barcode lookup turns a GTIN into a medication name with the `medications`
table. The application fills this table with all medicines authorised in
Switzerland.

## Source

Compared in December 2026:

| | Swissmedic open data | Refdata article database |
| --- | --- | --- |
| Content | All authorised human and veterinary medicines | The same medicines with a GTIN, plus non-pharma products |
| GTIN | Not included, built from the Swissmedic numbers | Included |
| Update | Monthly | Daily |
| Access | Public download | Registration in the Refdata developer portal |
| Cost and terms | Free, also for commercial use. Naming the source is recommended. | Unrestricted use. Refdata must be named as the source. |

**Decision: Swissmedic.** It is the official source, needs no account or API key,
and its names are sufficient. Refdata is the alternative if products without a
Swissmedic authorisation are needed later.

Source: Swissmedic,
[Data relating to human and veterinary medicines](https://opendata.swiss/en/perma/ZL172@swissmedic).

## Import

`CatalogImportJob` downloads
[`OGD.zip`](https://ogd.swissmedic.cloud/ogd-arzneimittel/Daten/OGD.zip) (about
3 MB) shortly after each start and daily at 04:30. The daily run asks with the
`ETag` and downloads the file only if it has changed.

| Column | Source |
| --- | --- |
| `gtin` | `7680` + authorisation number (5 digits) + pack code (3 digits) + GS1 check digit |
| `name` | `SEQUENZNAME` in `OGD-Sequenzen.XML`, with the strength if the product has several |
| `manufacturer` | `FIRMENNAME` of the authorisation holder in `OGD-Adressen.XML` |

- New packs are added and changed names are updated. Nothing is deleted, because
  users may still own a pack that is no longer sold.
- If the download or the format is broken, the job logs an error, the catalog
  keeps its data, and the next run tries again.
- `CATALOG_IMPORT_ENABLED=false` turns the import off.

## Limits

- The data has no disposal dates. A date differs for every package and comes only
  from a GS1 code such as DataMatrix.
- Names are in the language of the authorisation holder, so some are French.
- Medicines with a GTIN that does not start with `7680`, food supplements, medical
  devices and foreign packs are not found. The lookup then returns the date
  without a name, or `404` if the barcode has no date either.
