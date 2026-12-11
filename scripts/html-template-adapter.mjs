import {
  enrichDocumentV2_0,
  enrichDocumentV2_1,
  HTMLTemplate2_0,
  HTMLTemplate2_1,
  renderMarkdown,
} from '@secvisogram/html-template'

export function renderCsafHtml(csafJson, logoJson) {
  const csaf = JSON.parse(csafJson)
  const isCsaf21 = csaf.document?.csaf_version === '2.1'
  const enriched = isCsaf21
    ? enrichDocumentV2_1(csaf)
    : enrichDocumentV2_0(csaf)
  const document = renderMarkdown(enriched.document)
  let html = isCsaf21
    ? HTMLTemplate2_1({ document })
    : HTMLTemplate2_0({ document })

  if (logoJson) {
    const logo = JSON.parse(logoJson)
    const logoTag = `<img class="logo" src="data:${logo.mediaType};base64, ${logo.data}" alt="logo"/>`
    html = html.replace('</head>\n\n<body>\n  <h1>', `</head>\n\n<body>\n  ${logoTag}\n  <h1>`)
  }

  return html
}
