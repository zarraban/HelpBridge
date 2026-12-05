(() => {
    const login = document.getElementById('login-form');
    if (login) {
        login.addEventListener('submit', () => {
            document.getElementById('username').value =
                document.getElementById('accountType').value + ':' + document.getElementById('email').value.trim();
        });
    }

    const assistanceType = document.getElementById('assistanceType');
    const otherTypeField = document.getElementById('otherTypeField');
    if (assistanceType && otherTypeField) {
        const toggleOtherType = () => {
            const isOther = assistanceType.value === 'OTHER';
            otherTypeField.style.display = isOther ? '' : 'none';
            document.getElementById('otherAssistanceType').setAttribute('aria-required', String(isOther));
        };
        assistanceType.addEventListener('change', toggleOtherType);
        toggleOtherType();
    }

    document.querySelectorAll('input[type="file"][data-max-file-bytes]').forEach(input => {
        const validateFileSize = () => {
            const tooLarge = [...input.files].some(file => file.size > Number(input.dataset.maxFileBytes));
            input.setCustomValidity(tooLarge ? input.dataset.fileSizeMessage : '');
        };
        input.addEventListener('change', validateFileSize);
        validateFileSize();
    });

    document.querySelectorAll('form[data-submit-once]').forEach(form => {
        const buttons = [...form.querySelectorAll('button[type="submit"]')];
        const status = form.querySelector('[data-submit-status]');
        const reset = () => {
            delete form.dataset.submitting;
            form.removeAttribute('aria-busy');
            buttons.forEach(button => { button.disabled = false; });
            if (status) status.hidden = true;
        };
        form.addEventListener('submit', event => {
            if (event.defaultPrevented) return;
            if (form.dataset.submitting) {
                event.preventDefault();
                return;
            }
            form.dataset.submitting = 'true';
            form.setAttribute('aria-busy', 'true');
            buttons.forEach(button => { button.disabled = true; });
            if (status) status.hidden = false;
        });
        window.addEventListener('pageshow', reset);
    });

    const invalidField = [...document.querySelectorAll('[aria-invalid="true"]')]
        .find(field => !field.disabled && field.getClientRects().length > 0);
    if (invalidField) invalidField.focus();
})();
