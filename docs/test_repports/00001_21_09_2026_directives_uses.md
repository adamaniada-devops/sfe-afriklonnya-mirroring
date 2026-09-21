# Directive `vHasPermission` — Analyse et exemples d'utilisation

## 🔍 Analyse du code actuel

Le code est globalement correct, mais il y a **quelques points à améliorer** :

| Point | Problème |
|---|---|
| `mounted` uniquement | Si les permissions de l'utilisateur changent (login/logout, refresh token), l'élément ne sera pas ré-évalué. |
| Suppression physique | `removeElement` détruit l'élément : impossible de le réafficher sans re-render complet. Mieux vaut utiliser un commentaire placeholder. |
| `useAuthStore()` dans la directive | Doit être appelé dans le bon contexte (Pinia actif). OK si la directive est utilisée après `app.use(pinia)`. |
| Type de `binding.value` | `RawBindingValue` n'accepte pas `undefined` explicitement dans le typage générique de `Directive` — c'est accepté via `PermissionValue`. |

---

## ✅ Version corrigée (recommandée)

```ts
import type { Directive, DirectiveBinding } from 'vue';
import { useAuthStore } from '@/store/auth';

/** Valeur acceptée par la directive */
export type PermissionValue = string | string[] | null | undefined;

/** Forme objet (optionnelle) pour spécifier le mode */
export interface HasPermissionOptions {
  permissions: PermissionValue;
  mode?: 'any' | 'all';
}

type RawBindingValue = PermissionValue | HasPermissionOptions;

/** Normalise la valeur : string | string[] → { permissions, mode } */
function normalize(
  raw: RawBindingValue,
  binding: DirectiveBinding,
): { permissions: PermissionValue; mode: 'any' | 'all' } {
  let permissions: PermissionValue;
  let mode: 'any' | 'all' = 'any';

  if (
    raw &&
    typeof raw === 'object' &&
    !Array.isArray(raw) &&
    'permissions' in raw
  ) {
    permissions = (raw as HasPermissionOptions).permissions;
    mode = (raw as HasPermissionOptions).mode ?? 'any';
  } else {
    permissions = raw as PermissionValue;
  }

  // Les modificateurs sont prioritaires sur la forme objet
  if (binding.modifiers.all) mode = 'all';
  if (binding.modifiers.any) mode = 'any';

  return { permissions, mode };
}

/** Vrai si l'utilisateur satisfait la contrainte */
function isAllowed(
  auth: ReturnType<typeof useAuthStore>,
  value: PermissionValue,
  mode: 'any' | 'all',
): boolean {
  if (!value) return true; // rien demandé → autorisé
  const list = (Array.isArray(value) ? value : [value]).filter(
    (p): p is string => typeof p === 'string' && p.length > 0,
  );
  if (list.length === 0) return true;

  return mode === 'all'
    ? list.every((p) => auth.hasPermission(p))
    : auth.hasAnyPermission(list);
}

/** Placeholder pour restauration éventuelle */
const PLACEHOLDER = Symbol('v-has-permission');

/**
 * Applique ou retire l'élément selon les permissions.
 * On conserve l'élément en mémoire (via placeholder) plutôt que de le détruire.
 */
function applyVisibility(
  el: HTMLElement & { [PLACEHOLDER]?: Comment },
  allowed: boolean,
): void {
  const parent = el.parentNode;
  if (!parent) return;

  if (allowed) {
    // Restaurer si un placeholder existe
    const placeholder = el[PLACEHOLDER];
    if (placeholder && placeholder.parentNode) {
      placeholder.parentNode.replaceChild(el, placeholder);
      delete el[PLACEHOLDER];
    }
  } else if (!el[PLACEHOLDER]) {
    // Créer un placeholder commentaire à la place
    const placeholder = document.createComment('v-has-permission');
    parent.replaceChild(placeholder, el);
    el[PLACEHOLDER] = placeholder;
  }
}

export const vHasPermission: Directive<HTMLElement, RawBindingValue> = {
  mounted(el, binding) {
    const auth = useAuthStore();
    const { permissions, mode } = normalize(binding.value, binding);
    applyVisibility(el, isAllowed(auth, permissions, mode));
  },

  updated(el, binding) {
    // Ré-évaluation si la valeur ou les permissions changent
    if (binding.value === binding.oldValue) return;
    const auth = useAuthStore();
    const { permissions, mode } = normalize(binding.value, binding);
    applyVisibility(el, isAllowed(auth, permissions, mode));
  },

  unmounted(el) {
    delete (el as any)[PLACEHOLDER];
  },
};
```

---

## 📦 Enregistrement global

Dans `main.ts` :

```ts
import { createApp } from 'vue';
import { createPinia } from 'pinia';
import App from './App.vue';
import { vHasPermission } from '@/directives/hasPermission';

const app = createApp(App);

app.use(createPinia());
app.directive('has-permission', vHasPermission);

app.mount('#app');
```

> ⚠️ L'ordre importe : `createPinia()` **avant** toute utilisation de la directive, sinon `useAuthStore()` échoue.

---

## 🧩 Exemples d'utilisation

### 1. Permission unique (string)

```vue
<template>
  <button v-has-permission="'invoice.create'">
    Créer une facture
  </button>
</template>
```

### 2. Plusieurs permissions — mode `any` (défaut)

Affiche si l'utilisateur possède **au moins une** des permissions :

```vue
<template>
  <button v-has-permission="['invoice.edit', 'invoice.delete']">
    Modifier / Supprimer
  </button>
</template>
```

Ou avec le modificateur explicite :

```vue
<template>
  <button v-has-permission.any="['invoice.edit', 'invoice.delete']">
    Modifier / Supprimer
  </button>
</template>
```

### 3. Plusieurs permissions — mode `all`

Affiche uniquement si l'utilisateur possède **toutes** les permissions :

```vue
<template>
  <button v-has-permission.all="['invoice.edit', 'invoice.certify']">
    Certifier et modifier
  </button>
</template>
```

### 4. Forme objet (équivalent plus lisible)

```vue
<template>
  <button
    v-has-permission="{ permissions: ['invoice.edit', 'invoice.certify'], mode: 'all' }"
  >
    Certifier
  </button>
</template>
```

### 5. Tableau dynamique (réactif)

```vue
<script setup lang="ts">
import { computed } from 'vue';
import { useAuthStore } from '@/store/auth';

const auth = useAuthStore();

const requiredPermissions = computed(() => {
  const perms = ['report.x.view'];
  if (auth.isAdmin) perms.push('report.z.generate');
  return perms;
});
</script>

<template>
  <button v-has-permission="requiredPermissions">
    Générer le rapport
  </button>
</template>
```

> ⚠️ Comme la directive n'écoute pas les changements de permissions **de l'utilisateur lui-même** (elle n'est déclenchée que si `binding.value` change), préférez dans ce cas un `v-if="auth.hasAnyPermission([...])"` si le store peut muter en cours de route. La version corrigée gère au moins le cas où la **valeur du binding** change.

### 6. Utilisation avec `null` / `undefined` (autorisé)

```vue
<template>
  <!-- Autorisé : aucune contrainte -->
  <div v-has-permission="null">Toujours visible</div>
</template>
```

---

## 🆚 Alternative recommandée : `v-if` avec méthode du store

Pour les cas dynamiques (permissions qui peuvent changer après login/logout), préférez :

```vue
<script setup lang="ts">
import { useAuthStore } from '@/store/auth';
const auth = useAuthStore();
</script>

<template>
  <button v-if="auth.hasPermission('invoice.edit')">
    Modifier
  </button>

  <button v-if="auth.hasAnyPermission(['invoice.edit', 'invoice.delete'])">
    Actions
  </button>
</template>
```

La directive reste utile pour **alléger le template** et **centraliser** la logique, mais le `v-if` est plus simple à raisonner quand la réactivité entre en jeu.

---

## 📋 Cas concret pour ton projet (factures)

```vue
<template>
  <!-- Bouton visible seulement si la facture n'est pas certifiée ET l'utilisateur a la permission -->
  <button
    v-if="!invoice.isCertified"
    v-has-permission="'invoice.edit'"
    @click="editInvoice(invoice)"
  >
    Modifier la facture
  </button>

  <!-- Bouton de certification : permission + état -->
  <button
    v-if="!invoice.isCertified"
    v-has-permission.all="['invoice.certify', 'invoice.sign']"
    @click="certifyInvoice(invoice)"
  >
    Certifier
  </button>

  <!-- Bouton Z : réservé aux responsables -->
  <button
    v-has-permission="'report.z.generate'"
    @click="generateZReport"
  >
    Clôture Z
  </button>
</template>
```

---

## 🎯 Résumé des améliorations apportées

1. ✅ Conservation de l'élément (placeholder commentaire) au lieu de le détruire → possibilité de restauration.
2. ✅ Hook `updated` pour ré-évaluer quand la **valeur du binding** change.
3. ✅ Hook `unmounted` pour nettoyer la référence.
4. ✅ Exemples d'utilisation complets (string, tableau, `.all`, objet, dynamique).
5. ⚠️ Note sur la limite : la directive ne réagit pas aux **mutations du store** sans changement de binding → utiliser `v-if` pour ces cas.
