/*
 *    Copyright 2010-2026 the original author or authors.
 *
 *    Licensed under the Apache License, Version 2.0 (the "License");
 *    you may not use this file except in compliance with the License.
 *    You may obtain a copy of the License at
 *
 *       https://www.apache.org/licenses/LICENSE-2.0
 *
 *    Unless required by applicable law or agreed to in writing, software
 *    distributed under the License is distributed on an "AS IS" BASIS,
 *    WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 *    See the License for the specific language governing permissions and
 *    limitations under the License.
 */
const supplyForm = document.getElementById('supplyEstimateForm');
const addSupplies = document.getElementById('addSelectedSupplies');
const selectedTotal = document.getElementById('selectedSupplyTotal');
const rows = Array.from(supplyForm.querySelectorAll('fieldset'), (row) => ({
  owned: row.querySelector('[name="ownedIds"]'),
  additional: row.querySelector('input[type="number"]'),
  selected: row.querySelector('[name="cartSupplyIds"]'),
  price: row.querySelector('[data-cart-price]'),
  quantity: row.querySelector('[data-cart-quantity]')
}));
let adding = false;
let lastSelection;

function updateSupplies() {
  let totalCents = 0n;
  let selectedCount = 0;
  let valid = true;
  rows.forEach(({owned, additional, selected, price, quantity}) => {
    additional.disabled = owned.checked;
    if (!selected) {
      return;
    }
    selected.disabled = owned.checked;
    if (owned.checked) {
      selected.checked = false;
    }
    const validQuantity = additional.validity.valid && /^[0-9]+$/.test(additional.value);
    const count = owned.checked ? 0 : validQuantity ? Number(additional.value) + 1 : null;
    quantity.value = count === null ? '—' : String(count);
    if (selected.checked) {
      selectedCount++;
      valid = valid && validQuantity;
      if (validQuantity) {
        const [whole, fraction = ''] = price.value.split('.');
        const unitCents = BigInt(whole) * 100n + BigInt(fraction.padEnd(2, '0'));
        totalCents += unitCents * BigInt(count);
      }
    }
  });
  if (addSupplies) {
    addSupplies.disabled = adding || selectedCount === 0 || !valid;
    const won = (totalCents / 100n).toLocaleString('ko-KR');
    selectedTotal.value = selectedCount === 0 ? '미선택' : valid ? won + '원' : '수량을 확인해 주세요';
  }
}

function newCartRequestId() {
  const bytes = crypto.getRandomValues(new Uint8Array(16));
  bytes[6] = (bytes[6] & 15) | 64;
  bytes[8] = (bytes[8] & 63) | 128;
  const hex = Array.from(bytes, (byte) => byte.toString(16).padStart(2, '0')).join('');
  return [hex.slice(0, 8), hex.slice(8, 12), hex.slice(12, 16), hex.slice(16, 20), hex.slice(20)].join('-');
}

// 후보 변경 시 서버 견적 재계산
supplyForm.addEventListener('change', (event) => {
  if (event.target.matches('[data-supply-option]')) {
    supplyForm.requestSubmit();
  }
});
supplyForm.addEventListener('input', updateSupplies);
supplyForm.addEventListener('change', updateSupplies);
supplyForm.addEventListener('submit', (event) => {
  if (adding) {
    event.preventDefault();
    return;
  }
  if (!addSupplies || event.submitter !== addSupplies) {
    return;
  }
  const selection = JSON.stringify(rows.filter(({selected}) => selected && selected.checked)
      .map(({selected, additional}) => [selected.value, Number(additional.value)]));
  if (lastSelection !== undefined && lastSelection !== selection) {
    supplyForm.elements.namedItem('cartRequestId').value = newCartRequestId();
  }
  lastSelection = selection;
  adding = true;
  addSupplies.disabled = true;
});

const confirmationForm = document.getElementById('supplyPriceConfirmationForm');
if (confirmationForm) {
  const confirmPrice = confirmationForm.querySelector('button');
  confirmationForm.addEventListener('submit', (event) => {
    if (confirmPrice.disabled) {
      event.preventDefault();
    }
    confirmPrice.disabled = true;
  });
  window.addEventListener('pageshow', () => {
    confirmPrice.disabled = false;
  });
}
window.addEventListener('pageshow', () => {
  adding = false;
  updateSupplies();
});
updateSupplies();
