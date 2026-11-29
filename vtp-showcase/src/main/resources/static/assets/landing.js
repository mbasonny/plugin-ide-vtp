(function () {
  'use strict';
  var usage = [
    '@Service',
    'public class CatalogueService {',
    '',
    '    public DTOProduitPrix_achatNom lire(long id) {',
    '        return DTOProduitPrix_achatNom.of(repository.findById(id));',
    '    }',
    '',
    '    public Produit modifier(long id, DTOProduitPrix_ventte patch) {',
    '        return patch.merge(charger(id));',
    '    }',
    '}'
  ].join('\n');
  var typo = usage.indexOf('DTOProduitPrix_ventte');
  document.getElementById('hero-usage').innerHTML = VtpHighlight.render(usage, [
    { start: typo, end: typo + 'DTOProduitPrix_ventte'.length, kind: 'error' }
  ]) + '<span class="tk-com">// [VTP] Unknown field \'Prix_ventte\'. Did you mean \'Prix_vente\'?</span>';

  var record = [
    'public record DTOProduitPrix_achatNom(',
    '        @DecimalMin("0.0") BigDecimal prixAchat,',
    '        @NotBlank String nom) {',
    '',
    '    public static DTOProduitPrix_achatNom of(Produit source) { ... }',
    '    public Produit toEntity() { ... }',
    '    public Produit merge(Produit target) { ... }  // id, createdAt protégés',
    '}'
  ].join('\n');
  document.getElementById('hero-record').innerHTML = VtpHighlight.render(record, []);

  var fmt = new Intl.NumberFormat('fr-CA');
  function esc(s) { return String(s == null ? '' : s).replace(/[&<>"]/g, function (c) { return ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;' })[c]; }); }

  fetch('/api/produits').then(function (r) { return r.json(); }).then(function (rows) {
    document.getElementById('catalogue').innerHTML = rows.map(function (p) {
      return '<tr><td><code>' + esc(p.reference) + '</code></td><td>' + esc(p.nom) + '</td><td><span class="pill">' +
        esc((p.categorie || '').replace('_', ' / ')) + '</span></td><td class="num">' + fmt.format(p.prixVente) +
        '</td><td class="num">' + esc(p.stock) + '</td></tr>';
    }).join('') || '<tr><td colspan="5" class="hint">Catalogue vide</td></tr>';
  }).catch(function () {
    document.getElementById('catalogue').innerHTML = '<tr><td colspan="5" class="hint">API indisponible</td></tr>';
  });

  fetch('/api/registry').then(function (r) { return r.json(); }).then(function (rows) {
    document.getElementById('registry').innerHTML = rows.map(function (e) {
      return '<li><code>' + esc(e.name) + '</code> ' + (e.alias ? '<span class="pill amber">alias</span>' : '') +
        '<small>' + esc(e.properties.join(', ')) + '</small></li>';
    }).join('');
  }).catch(function () { /* registry is optional on the landing page */ });
})();
