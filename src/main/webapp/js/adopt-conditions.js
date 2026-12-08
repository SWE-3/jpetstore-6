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
(function () {
  'use strict';

  const hasPets = document.querySelectorAll('input[name="hasPets"]');
  const petKinds = document.getElementById('petKinds');
  function updatePets() {
    const selected = Array.from(hasPets).find(input => input.checked);
    petKinds.disabled = selected?.value === 'false';
    petKinds.required = selected?.value === 'true';
    if (petKinds.disabled) petKinds.value = '';
  }
  hasPets.forEach(input => input.addEventListener('change', updatePets));
  updatePets();

  const categories = document.querySelectorAll('input[name="preferredCategoryIds"]');
  function updateCategories() {
    const selected = Array.from(categories).filter(input => input.checked).map(input => input.closest('label').querySelector('.category-name').textContent.trim());
    document.getElementById('category-status').textContent = selected.length
      ? '선택한 반려동물: ' + selected.join(', ') : '선택한 반려동물이 없습니다.';
  }
  categories.forEach(input => input.addEventListener('change', updateCategories));
  updateCategories();

  const fileInput = document.getElementById('conditionPhoto');
  const preview = document.getElementById('conditionPhotoPreview');
  const remove = document.getElementById('removeConditionPhoto');
  const status = document.getElementById('photo-status');
  const savedSource = preview.getAttribute('src');
  let objectUrl;
  function releasePreview() {
    if (objectUrl) URL.revokeObjectURL(objectUrl);
    objectUrl = null;
    preview.removeAttribute('src');
    preview.hidden = true;
  }
  function restoreSaved() {
    releasePreview();
    if (savedSource && !remove.checked) {
      preview.src = savedSource;
      preview.hidden = false;
    }
  }
  fileInput.addEventListener('change', function () {
    const file = fileInput.files[0];
    if (!file) {
      restoreSaved();
      return;
    }
    if (!fileInput.accept.split(',').includes(file.type) || file.size > Number(fileInput.dataset.maxBytes)) {
      fileInput.value = '';
      restoreSaved();
      status.textContent = '허용 형식과 최대 용량을 확인하고 사진을 다시 선택해 주세요.';
      return;
    }
    releasePreview();
    remove.checked = false;
    objectUrl = URL.createObjectURL(file);
    preview.src = objectUrl;
    preview.hidden = false;
    status.textContent = '사진을 선택했습니다. 조건 저장 시 업로드됩니다.';
  });
  preview.addEventListener('error', function () {
    if (objectUrl) {
      fileInput.value = '';
      restoreSaved();
      status.textContent = '사진을 읽을 수 없습니다. 다른 사진을 선택해 주세요.';
    }
  });
  remove.addEventListener('change', function () {
    fileInput.value = '';
    restoreSaved();
    status.textContent = remove.checked ? '조건 저장 시 사진이 삭제됩니다.' : '사진 삭제를 취소했습니다.';
  });
  window.addEventListener('pagehide', function () {
    if (objectUrl) URL.revokeObjectURL(objectUrl);
  });
}());
