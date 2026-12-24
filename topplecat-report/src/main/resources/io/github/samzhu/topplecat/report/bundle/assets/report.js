(() => {
  const page = JSON.parse(document.getElementById('topplecat-report-data').textContent);
  const data = page.view || page;
  const exactJsonValues = page.exactJsonValues || Object.create(null);
  const exactJsonPointers = new WeakMap();
  const childJsonPointer = (pointer, segment) =>
    `${pointer}/${String(segment).replace(/~/g, '~0').replace(/\//g, '~1')}`;
  const indexExactJsonPointers = () => {
    const entries = Object.keys(exactJsonValues);
    if (!entries.length) return;
    exactJsonPointers.set(page, '');
    for (const exactPointer of entries) {
      let value = page;
      let pointer = '';
      for (const segment of exactPointer.slice(1).split('/')) {
        const key = segment.replace(/~1/g, '/').replace(/~0/g, '~');
        if (!value || typeof value !== 'object') break;
        if (Array.isArray(value) && /^(0|[1-9]\d*)$/.test(key) && Number(key) < value.length) {
          value = value[Number(key)];
        } else if (Object.hasOwn(value, key)) {
          value = value[key];
        } else {
          break;
        }
        pointer = childJsonPointer(pointer, key);
        if (value && typeof value === 'object') exactJsonPointers.set(value, pointer);
      }
    }
  };
  indexExactJsonPointers();
  const reviewIndex = page.schemaVersion === 'topplecat.class-review-index.v1';
  const presentation = JSON.parse(document.getElementById('topplecat-report-presentation').textContent);
  const catalogs = {
    en: {
      'property.discarded': 'Discarded generator inputs', 'property.discardedReason': "This input did not meet this run's generated-input range.", 'property.previous': 'Previous page', 'property.next': 'Next page', 'property.page': 'Page {0} of {1}',
      'mutation.noAttributed': 'No mutation was exactly attributed to this AC in the current run.',
      'technical.heading': 'Technical evidence', 'technical.description': 'Canonical Gate names, run metadata, and producer details remain here for audit. They do not replace the AC explanations above.', 'verification.needsAttention': 'Needs attention', 'verification.allAcs': 'All ACs', 'verification.acResult': 'Verification result', 'verification.incompleteAc': 'This AC could not be fully assessed.', 'verification.failedAc': 'Verification found a problem for this AC.', 'verification.passedAc': 'Verification passed for this AC.', 'verification.readingToolbar': 'AC reading controls', 'verification.expandAll': 'Expand all ACs', 'verification.collapseAll': 'All ACs: key results only', 'verification.expandThis': 'Expand this AC', 'verification.collapseThis': 'This AC: key result only', 'verification.stopBulk': 'Stop and show key results', 'verification.expanding': 'Expanding {0} of {1}', 'verification.expandedAll': 'All AC reader details are open.', 'verification.someExpanded': 'Some AC reader details are open.', 'verification.keyResultsOnly': 'All ACs show key results only.', 'verification.expansionInterrupted': 'Expansion stopped after {0} of {1} ACs.', 'verification.readerDetails': 'Reader details for {0}',
      'phase.GIVEN': 'Given', 'phase.WHEN': 'When', 'phase.THEN': 'Then', 'phase.AND': 'And',
      'scenario.argument': 'Case argument', 'http.request': 'Request example', 'http.response': 'Response example',
      'http.fixed': 'Fixed example', 'http.mixedHint': 'This block may contain a second HTTP message. Use one code block per message. Expand to see the original.',
      'http.headers': 'Headers', 'http.body': 'Body', 'http.omitted': 'Not shown in this example', 'http.raw': 'Original HTTP example',
      'scenario.unavailable': 'Scenario source is unavailable.', 'scenario.aria': 'Given When Then scenario', 'bdd.openSource': 'Open Java declaration', 'bdd.openMethodSource': 'View Java method source', 'bdd.noneFlags': 'no external flags', 'bdd.scenario': 'Scenario', 'bdd.checkLink': 'Check {0} · BDD Step {1}', 'bdd.stepNumber': 'Step {0}', 'bdd.checkNumber': 'Check {0}', 'bdd.expectedAbsent': 'No exact comparison result is available for this operation.', 'bdd.expectedRecorded': '{0} comparison recorded in {1}.',
      'bdd.scenario': 'Scenario',
      'bdd.operation': 'Operation {0}',
      'bdd.operationNumber': 'Operation {0}',
      'bdd.checkLink': 'Check {0} · BDD Step {1}',
      'bdd.expected': 'Expected', 'bdd.actual': 'actual',
      'bdd.inputDeclaration': 'The test declares these inputs. Checking what the client sent requires a separate assertion.',
      'bdd.apiDescriptionQualifier': "API descriptions add context. Test assertions determine the outcome.", 'bdd.apiDescriptionSource': 'From {0}', 'bdd.noteOrigin.OPENAPI': 'OpenAPI', 'bdd.noteOrigin.GRAPHQL': 'GraphQL', 'bdd.noteCheck': 'Check {0}',
      'bdd.interfaceSource': 'Interface declaration {0}. Service identity and route registration are unconfirmed.',
      'bdd.checks': 'Checks',
      'bdd.failureObserved': 'Observed',
      'bdd.failureCompared': 'Compared with',
      'bdd.operator.equal': 'must equal',
      'bdd.operator.notEqual': 'must differ from',
      'bdd.operator.nonBlank': 'must be a non-blank string',
      'bdd.operator.notNonBlank': 'must be an empty or whitespace-only string',
      'bdd.operator.matches': 'must match',
      'bdd.operator.notMatches': 'must not match',
      'bdd.operator.find': 'must contain a region that matches',
      'bdd.operator.notFind': 'must contain no region that matches',
      'bdd.operator.lookingAt': 'must match from its start',
      'bdd.operator.notLookingAt': 'must not match from its start',
      'bdd.exactScope': 'against the entire string',
      'bdd.searchScope': 'by searching the string',
      'bdd.prefixScope': 'from the start of the string',
      'bdd.method': 'Method',
      'bdd.location': 'Redirect URL from the Location response header of operation {0}',
      'bdd.encoding': 'Encoding',
      'bdd.inputLocation.FORM': 'form body field',
      'bdd.inputLocation.QUERY': 'query parameter',
      'bdd.inputLocation.HEADER': 'header',
      'bdd.inputLocation.BODY': 'body',
      'bdd.inputLocation.PATH': 'path value',
      'bdd.inputLocation.ARGUMENT': 'method argument',
      'bdd.caseValue': 'Open case data',
      'bdd.openCaseData': 'Open complete case data',
      'bdd.reviewOnly': 'Declared rule. Review has not run it.',
      'bdd.verifyMissing': 'No result was recorded for this check.',
      'bdd.verifyNoOccurrence': 'No matching runtime Step occurrence is available.',
      'bdd.verifySkipped': 'This Step was skipped. Its checks have no result.',
      'bdd.notDeclared': 'Not declared',
      'bdd.invalid': 'The comparison could not be evaluated.',
      'bdd.passed': 'Passed',
      'bdd.failed': 'Failed',
      'bdd.opaqueChecks': 'No operation checks are declared here. Other Java assertions remain in the source.',
      'bdd.regexFlags': 'Pattern behavior',
      'bdd.patternSource': 'Pattern input',
      'bdd.left': 'Observed value',
      'bdd.right': 'Compared with',
      'bdd.failurePoint': 'Failure point',
      'bdd.source': 'Java source and call site',
      'bdd.sourceUnavailable': 'Java source is unavailable.',
      'bdd.noValue': 'No case value is available at this path.',
      'bdd.resultStatus.PASSED': 'Passed',
      'bdd.resultStatus.FAILED': 'Failed',
      'bdd.resultStatus.INVALID': 'Could not be evaluated',
      'bdd.resultStatus.SKIPPED': 'Skipped',
      'bdd.expectedCheck': 'Expected value check',
      'bdd.observed': 'Observed',
      'bdd.expectedValue': 'Expected',
      'bdd.backToOperation': 'Back to operation {0}',
      'bdd.sourceDetails': 'Java',
      'bdd.sourceCodeRegion': 'Java source code',
      'bdd.noOperationResult': 'No result was recorded for this declared operation.',
      'bdd.failureActual': 'Observed {0}',
      'bdd.failureExpected': 'Expected {0}',
      'bdd.failedComparison': 'The recorded comparison failed.',
      'bdd.failureStep': 'Recorded on BDD Step {0}',
      'bdd.failureCase': 'Case {0} · {1}',
      'bdd.failureReference': 'Reference',
      'bdd.failurePattern': 'Java pattern',
      'bdd.failureCheck': 'Check {0} did not pass',
      'bdd.failureRule': 'Declared rule',
      'bdd.failureCouldNotEvaluate': 'Could not be evaluated.',
      'bdd.failureMismatch': 'Mismatch. The actual value differs from the expected value.',
      'bdd.failureWholeValue': 'whole observation',
      'bdd.failureGroup': 'Expected group',
      'bdd.noteResultLink': 'Recorded result',
      'bdd.failureDiagnostic.OBSERVED_OPERAND_MISSING': 'The field to check is missing.',
      'bdd.failureDiagnostic.COMPARISON_OPERAND_MISSING': 'The field to compare it with is missing.',
      'bdd.failureDiagnostic.NON_BLANK_OPERAND_NOT_STRING': 'The value to check must be a JSON string.',
      'bdd.failureDiagnostic.PATTERN_INPUT_MISSING': 'The specified regular expression is missing.',
      'bdd.failureDiagnostic.REGEX_OPERAND_NOT_STRING': 'The value being checked must be a JSON string.',
      'bdd.failureDiagnostic.PATTERN_NOT_STRING': 'The specified regular expression must be a JSON string.',
      'bdd.failureDiagnostic.INVALID_REGEX_SYNTAX': 'Invalid Java regular expression syntax.',
      'bdd.failureDiagnostic.INVALID_REGEX_FLAGS': 'The Java regular expression flags are invalid.',
      'bdd.pattern': 'Pattern',
      'bdd.noExpectedValue': 'No expected value is available.',
      'bdd.patternJavaSource': 'Java declaration',
      'bdd.noExternalFlags': 'no external flags · case-sensitive by default · inline flags may apply',
      'bdd.externalFlags': 'external flags',
      'bdd.caseSensitiveDefault': 'case-sensitive by default · inline flags may apply',
      'bdd.caseInsensitiveFlag': 'case-insensitive flag · inline flags may change parts',
      'bdd.wholeValue': 'whole value',
      'bdd.expectedStatus': 'expected status {0}',
      'bdd.actual': 'actual',
      'bdd.expectedValueLabel': 'expected',
      'visibility.hidden': 'Reviewer case', 'visibility.public': 'Public case',
      'method.source': 'Acceptance Method source', 'method.unavailable': 'Acceptance Method source is unavailable.',
      'inputs': 'Case inputs', 'expectedResult': 'Expected result', 'case.expectedData': 'Complete expected result', 'case.completeData': 'Complete case data', 'case.otherInputs': 'Other case inputs', 'case.otherExpected': 'Other expected groups', 'common.none': 'None',
      'property.declarations': 'Property declarations', 'property.tries': '{0} tries, at most {1} discards and {2} shrinks.', 'property.details': 'Property source and technical details',
      'advisory.heading': 'Contract Quality Advisories', 'advisory.description': 'These reviewer-only observations are non-blocking. They do not add a business rule, change an execution result, or alter a Gate.', 'advisory.for': 'for', 'advisory.publicRows': 'Public rows: {0}.', 'advisory.reviewerRows': 'Reviewer rows: {0}.',
      'review.noRows': 'No typed case rows were recorded.', 'review.caseHeading': 'Case {0}', 'review.caseData': 'Example data and Java sources', 'review.classReferences': 'Class reference material', 'review.javaSources': 'Java source declarations',
      'queryFiles.review': 'Identified test query files', 'queryFiles.verification': 'Test query files matching the seal', 'queryFiles.neutral': 'Test query files', 'queryFiles.fileSteps': '{0}, {1}', 'queryFiles.stepOne': 'Step {0}', 'queryFiles.stepMany': 'Steps {0}', 'queryFiles.unconfirmedOne': 'Step {0} has a query without a confirmed test file', 'queryFiles.unconfirmedMany': 'Steps {0} have queries without confirmed test files',
      'queryFiles.note': 'These are public test file references; they do not show that a query ran.',
      'review.schema': 'Structured data model', 'review.column': 'Column', 'review.type': 'Type', 'review.nullable': 'Nullable', 'review.description': 'Description', 'review.rule': 'Rule', 'review.default': 'Default value', 'review.generation': 'Generation', 'review.yes': 'Yes', 'review.no': 'No', 'review.unspecified': 'Not specified', 'review.constraints': 'Constraints for {0}', 'review.constraint': 'Constraint', 'review.kind': 'Kind', 'review.columns': 'Columns', 'review.references': 'References', 'review.PRIMARY_KEY': 'Primary key', 'review.UNIQUE': 'Unique', 'review.FOREIGN_KEY': 'Foreign key', 'review.sharedTables': 'Shared table definitions', 'review.usedBy': 'Specs that reference this table',
      'review.examples': 'Examples. Prepared, not executed', 'review.commonScenario': 'Common Scenario from the compiler', 'review.exampleCaseId': 'Case ID', 'review.exampleVisibility': 'Visibility', 'review.inputGroup': 'Case inputs', 'review.expectedGroup': 'Expected result', 'review.publicCase': 'Public case', 'review.reviewerCase': 'Reviewer case', 'review.missing': 'Missing from this row',
      'review.notice': 'Specification prepared, not executed', 'review.outline': 'On this page', 'review.outlineNav': 'Page navigation', 'review.advisories': 'Advisories',
      'review.classes': 'Java acceptance classes', 'review.classIndex': 'Spec Review index', 'review.classContext': 'Feature context', 'review.methodContext': 'Scenario context and reference examples', 'review.stepSource': 'Step source', 'review.stepUnavailable': 'Step source is unavailable.', 'review.expandCode': 'Show code example', 'review.classMethodDescription': 'Source of the Acceptance Method for this AC.', 'review.headingLink': 'Section: {0}', 'review.captionLink': 'Table: {0}', 'verification.scopeFromClass': 'Java acceptance class {0}',
      'gate.evidenceUnavailable': 'Current-run evidence is unavailable.', 'gate.canonicalReason': '{0}',
      'comparison.heading': 'Recorded comparisons', 'comparison.scope': 'Only differences recorded by failed checks appear here. This list cannot establish whether other rules were checked.', 'comparison.boundTo': 'Comparison recorded by Step', 'comparison.expected': 'Expected', 'comparison.path': 'Checked field', 'comparison.difference': 'Difference type', 'comparison.actual': 'Actual', 'comparison.missingValue': 'Missing', 'comparison.kind.CHANGED': 'Values differ', 'comparison.kind.MISSING_EXPECTED': 'Expected field is missing from actual result', 'comparison.kind.UNEXPECTED_ACTUAL': 'Actual result contains an unexpected field',
      'stepData.heading': 'Values passed to Steps', 'stepData.arguments': 'Technical values passed to',
      'case.publicRule': 'Acceptance Condition', 'case.scenario': 'Scenario and execution Steps', 'case.executionDetails': 'Show Scenario and execution details', 'case.failedStep': 'Failed or last reached Step', 'case.noStep': 'No Scenario Step was reached.', 'case.operationStepsMissing': 'This public case passed in JUnit, but its operation steps are missing from this run.', 'case.completeExpected': 'Show the complete expected result', 'case.completeData': 'Complete case data', 'case.otherInputs': 'Other case inputs', 'case.otherExpected': 'Other expected groups', 'case.rawFailure': 'Show raw failure and technical metadata', 'case.technicalDetails': 'Show technical details', 'case.noRawFailure': 'No raw failure was recorded.', 'case.expectedConsumption': 'Expected consumption', 'case.noCurrentRows': 'No current rows were available for this area.',
      'property.none': 'No Property declaration applied to this scope.', 'property.results': '{0} of {1} requested generated inputs completed; discarded inputs: {2}.', 'property.failed': 'A generated input violated this Property, so this check stopped early.', 'property.original': 'Original counterexample', 'property.shrunk': 'Simplified counterexample', 'property.replay': 'Replay token', 'property.discarded': 'Discarded generator inputs', 'property.discardedReason': "This input did not meet this run's generated-input range.", 'property.previous': 'Previous page', 'property.next': 'Next page', 'property.page': 'Page {0} of {1}',
      'acResults.publicAcceptance': 'Public Acceptance', 'acResults.hiddenTests': 'Hidden Tests', 'acResults.expectedResult': 'Expected Result Check', 'acResults.propertyTesting': 'Property-Based Testing', 'acResults.mutationTesting': 'Mutation Testing', 'acResults.passed': 'Passed', 'acResults.failed': 'Problem found', 'acResults.incomplete': 'Unable to assess', 'acResults.disabled': 'Disabled', 'acResults.notApplicable': 'Not applicable', 'acResults.comparisonCompleted': 'Comparison completed', 'acResults.recordedReason': 'Recorded reason: {0}', 'acResults.publicCases': 'Public Acceptance cases', 'acResults.hiddenCases': 'Hidden Test cases',
      'safeguard.disabled': 'This safeguard was disabled by the sealed verification policy for this run.', 'safeguard.notApplicable': 'No declaration for this safeguard applies to this AC in the selected scope.', 'safeguard.reason.CASE_FAILED': 'At least one recorded case produced a result different from the acceptance expectation.', 'safeguard.reason.ALL_CASES_PASSED': 'All recorded cases produced the accepted result.', 'safeguard.reason.NARRATIVE_RECORD_MISSING': 'JUnit passed this public acceptance case, but its operation steps are missing from this run.', 'safeguard.reason.NO_CASE_EVIDENCE': 'No current-run case result was available for this AC.', 'safeguard.reason.EXPECTED_COMPARISON_MISSING': 'The run did not record whether the authored expected result was compared with the actual result.', 'safeguard.reason.EXPECTED_NOT_COMPARED': 'An authored expected result was available, but the acceptance code did not compare it with the actual result.', 'safeguard.reason.EXPECTED_COMPARISON_COMPLETED': 'All authored expected results were compared with actual results. This means the comparisons ran, not that the values matched. See Public Acceptance and the differences below for equality.', 'safeguard.reason.NO_EXPECTED_RESULT': 'This AC has no authored expected result to compare.', 'safeguard.reason.PROPERTY_COUNTEREXAMPLE': 'A generated input violated the authored Property rule.', 'safeguard.reason.PROPERTY_EVIDENCE_INCOMPLETE': 'Property-Based Testing did not produce complete current-run evidence.', 'safeguard.reason.PROPERTY_COMPLETED': 'All completed generated inputs satisfied the authored Property rule.', 'safeguard.reason.NO_PROPERTY': 'This AC has no Property declaration in the current scope.', 'safeguard.reason.MUTATION_BASELINE_FAILED': 'Public Acceptance did not provide a passing run baseline, so Mutation Testing could not assess this AC.', 'safeguard.reason.MUTATION_EVIDENCE_UNAVAILABLE': 'The current run did not provide a trustworthy basis for assessing this AC with Mutation Testing.', 'safeguard.reason.MUTATION_PREPARATION_AMBIGUOUS': 'Mutation Testing stopped during preparation because selected Acceptance Methods could not be distinguished from unselected methods.', 'safeguard.reason.MUTATION_ORIGINAL_PROGRAM_FAILED': 'PIT stopped while testing the original program, so Mutation Testing could not be assessed.', 'safeguard.reason.MUTATION_NO_MUTANTS': 'PIT completed without producing mutations, so Mutation Testing could not assess this AC.', 'safeguard.reason.NO_MUTATION_ATTRIBUTED': 'No mutation was exactly attributed to this AC in the current run.', 'safeguard.reason.MUTATION_ATTRIBUTION_GAP': 'No mutation was exactly attributed to this Acceptance Method in the current run.', 'safeguard.reason.MUTATION_NOT_DETECTED': 'This rule missed at least one change linked to its public acceptance method.', 'safeguard.reason.MUTATION_DETECTED': 'Every attributed mutation was detected by this AC.', 'safeguard.reason.GATE_RECORDED': 'This safeguard cannot be assessed from trustworthy current-run evidence.',
      'mutation.intro': "Mutation Testing evaluates whether the public acceptance can detect simulated faults in production code. ToppleCat keeps this AC's public acceptance unchanged, alters only production code, and runs the acceptance again.", 'mutation.noAttributed': 'No mutation was exactly attributed to this AC in the current run.', 'mutation.technicalDetails': 'Mutation technical evidence', 'mutation.pitStatus': 'PIT status', 'mutation.detected': 'Detected', 'mutation.mutants': 'Mutants', 'mutation.profile': 'PIT {0}, managed profile {1}.', 'mutation.global': 'PIT producer outcome', 'mutation.detectedCount': '{0} producer mutations were detected by at least one test.', 'mutation.globalMeaning': 'This PIT-wide observation does not mean that every Acceptance Method detected every mutation.', 'mutation.producerCounts': '{0} producer mutations. {1} uniquely attributed. {2} unattributed.', 'mutation.operatorIds': 'Managed operator IDs', 'mutation.perAc': 'Per-AC attributed mutation assessment', 'mutation.perAcMeaning': 'Each selected AC is assessed only through its own public Acceptance Method. A different AC cannot supply detection credit.', 'mutation.ac': 'AC', 'mutation.covered': 'Attributed', 'mutation.detectedByMethod': 'Detected by this AC', 'mutation.rawOutcomes': 'Raw producer outcomes', 'mutation.rawFindings': 'Raw PIT findings', 'mutation.mutant': 'Mutation {0}', 'mutation.mutator': 'Mutator {0}. Detected: {1}.', 'mutation.coveringTests': 'coveringTests', 'mutation.killingTests': 'killingTests', 'mutation.succeedingTests': 'succeedingTests',
      'technical.heading': 'Technical evidence', 'technical.description': 'Canonical Gate names, run metadata, and producer details remain here for audit. They do not replace the AC explanations above.', 'problems.heading': 'Needs attention', 'problems.noEvidence': 'This run did not provide enough information to complete verification.', 'problems.none': 'No issues to review for this run.', 'problems.failedWithoutDetails': 'Verification found a problem, but no individual details were recorded.', 'verification.title': 'Verification Report', 'verification.pass': 'Verification passed', 'verification.fail': 'Verification found a problem', 'verification.incomplete': 'Verification incomplete', 'verification.aggregate': '{0} selected {1}: {2} passed, {3}, {4} could not be fully assessed.', 'verification.aggregateProblemOne': '{0} has a problem', 'verification.aggregateProblemMany': '{0} have a problem', 'verification.missingOperationSteps': 'Missing operation steps: {0}.', 'verification.allPublicCasesPassed': 'All {0} public cases passed.', 'verification.onePublicCasePassed': 'The public case passed.', 'verification.publicCasesPassed': '{0} of {1} public cases passed.', 'verification.unattributedPublicFailure': 'Public Acceptance reported a run-wide failure, but no individual case was identified.', 'verification.mutationPreparationFailed': 'Mutation Testing stopped during preparation because selected Acceptance Methods could not be distinguished from unselected methods.', 'verification.mutationOriginalProgramFailed': 'PIT stopped while testing the original program. Mutation detection could not be assessed.', 'verification.mutationOriginalProgramFailedOne': 'PIT stopped while testing the original program. One test failed in PIT. Mutation detection could not be assessed.', 'verification.mutationOriginalProgramFailedCount': 'PIT stopped while testing the original program. {0} tests failed in PIT. Mutation detection could not be assessed.', 'verification.mutationNoMutants': 'PIT completed without producing mutations, so Mutation Testing could not assess the contract.', 'verification.mutationUnknown': 'Mutation Testing did not provide trustworthy current-run evidence; its stopping point is unknown.', 'verification.needsAttention': 'Needs attention', 'verification.allAcs': 'All ACs', 'verification.acResult': 'Verification result', 'verification.incompleteAc': 'This AC could not be fully assessed.', 'verification.failedAc': 'Verification found a problem for this AC.', 'verification.passedAc': 'Verification passed for this AC.', 'verification.unavailable': 'unavailable', 'verification.run': 'Run ID: {0}. Started: {1}. Finished: {2}.', 'verification.fullContract': 'Full executable contract', 'verification.scopeFromAc': 'Selected by explicit AC IDs', 'verification.scope': '{0}: {1}. Hidden rows: {2}. Properties: {3}.', 'verification.scopeCounts': '{0}. Hidden rows: {1}. Properties: {2}.', 'verification.scopedPass': 'This PASS covers only the selected ACs; it does not mean the complete executable contract passed.', 'verification.filters': 'Verification report filters', 'verification.find': 'Find AC or case', 'verification.contractMatchesSeal': 'Contract Integrity passed: the complete executable contract matches its Mechanical Seal.', 'verification.contractMismatch': 'The current contract does not match its Mechanical Seal, so JUnit did not run. Review the approved contract and verification policy. Check protected query files if relevant.', 'verification.contractUnverified': 'This run could not verify the contract against its Mechanical Seal, so JUnit did not run. Check the seal and required resources, then review the contract and verification policy. If test query files are used, check that each file has only one readable source at test runtime.', 'verification.contractIntegrity': 'Contract Integrity', 'verification.publicAcceptance': 'Public Acceptance', 'verification.hiddenTests': 'Hidden Tests', 'verification.propertyTesting': 'Property-Based Testing', 'verification.mutationTesting': 'Mutation Testing', 'verification.outline': 'Verification',
      'shell.skipLink': 'Skip to report content', 'shell.outline': 'Report outline'
    },
    'zh-TW': {
      'property.discarded': '被捨棄的產生器輸入', 'property.discardedReason': '這個輸入不符合本次執行的產生輸入範圍。', 'property.previous': '上一頁', 'property.next': '下一頁', 'property.page': '第 {0} 頁，共 {1} 頁',
      'mutation.noAttributed': '本次執行沒有突變被精確歸因到這個 AC。',
      'technical.heading': '技術證據', 'technical.description': 'Canonical Gate 名稱、執行中繼資料與 producer 細節保留在此供稽核；它們不取代上方的 AC 說明。', 'verification.needsAttention': '需要注意', 'verification.allAcs': '所有 AC', 'verification.acResult': '驗證結果', 'verification.incompleteAc': '這個 AC 無法完成評估。', 'verification.failedAc': '這個 AC 發現問題。', 'verification.passedAc': '這個 AC 驗證通過。', 'verification.readingToolbar': 'AC 閱讀控制', 'verification.expandAll': '展開所有 AC', 'verification.collapseAll': '所有 AC：只看關鍵結果', 'verification.expandThis': '展開這個 AC', 'verification.collapseThis': '這個 AC：只看關鍵結果', 'verification.stopBulk': '停止並顯示關鍵結果', 'verification.expanding': '正在展開 {0}／{1}', 'verification.expandedAll': '所有 AC 的閱讀細節都已展開。', 'verification.someExpanded': '部分 AC 的閱讀細節已展開。', 'verification.keyResultsOnly': '所有 AC 都只顯示關鍵結果。', 'verification.expansionInterrupted': '已在 {0}／{1} 個 AC 後停止展開。', 'verification.readerDetails': '{0} 的閱讀細節',
      'verification.pass': '驗證通過', 'verification.fail': '驗證發現問題', 'verification.incomplete': '驗證資料不完整', 'verification.aggregate': '{0} 個選定 AC：{2} 個通過、{3}、{4} 個無法完成評估。', 'verification.aggregateProblemOne': '{0} 個發現問題', 'verification.aggregateProblemMany': '{0} 個發現問題', 'verification.missingOperationSteps': '缺少操作步驟紀錄：{0}。',
      'phase.GIVEN': '假設', 'phase.WHEN': '當', 'phase.THEN': '那麼', 'phase.AND': '且',
      'scenario.argument': '案例引數', 'http.request': '請求範例', 'http.response': '回應範例',
      'http.fixed': '固定示例', 'http.mixedHint': '此程式碼區塊可能包含第二則 HTTP 訊息。每段請只放一則。請展開查看原文。',
      'http.headers': '標頭 Headers', 'http.body': '內容 Body', 'http.omitted': '範例未列出', 'http.raw': '原始 HTTP 範例',
      'scenario.unavailable': '情境來源無法使用。', 'scenario.aria': '假設、當、那麼情境', 'bdd.openSource': '查看 Java 宣告', 'bdd.openMethodSource': '查看 Java 方法原始碼', 'bdd.noneFlags': '沒有外部旗標', 'bdd.scenario': '情境', 'bdd.checkLink': '檢查 {0} · 第 {1} 個 BDD 步驟', 'bdd.stepNumber': '第 {0} 步', 'bdd.checkNumber': '檢查 {0}', 'bdd.expectedAbsent': '此操作沒有可精確對應的比對結果。', 'bdd.expectedRecorded': '有 {0} 項比對記錄於{1}。',
      'bdd.scenario': '情境',
      'bdd.operation': '操作 {0}',
      'bdd.operationNumber': '操作 {0}',
      'bdd.checkLink': '檢查 {0} · 第 {1} 個 BDD 步驟',
      'bdd.expected': '預期', 'bdd.actual': '實際',
      'bdd.inputDeclaration': '測試宣告的輸入。實際送出的內容需另行驗證。',
      'bdd.apiDescriptionQualifier': 'API 說明提供背景。驗收以測試斷言為準。', 'bdd.apiDescriptionSource': '來源：{0}', 'bdd.noteOrigin.OPENAPI': 'OpenAPI', 'bdd.noteOrigin.GRAPHQL': 'GraphQL', 'bdd.noteCheck': '檢查 {0}',
      'bdd.interfaceSource': '參照介面宣告 {0}。尚未確認服務歸屬與路由註冊。',
      'bdd.checks': '檢查',
      'bdd.failureObserved': '實際觀察到',
      'bdd.failureCompared': '比對值',
      'bdd.operator.equal': '應等於',
      'bdd.operator.notEqual': '應不同於',
      'bdd.operator.nonBlank': '必須是非空白字串',
      'bdd.operator.notNonBlank': '必須是空字串或只含空白的字串',
      'bdd.operator.matches': '必須符合',
      'bdd.operator.notMatches': '不得符合',
      'bdd.operator.find': '必須包含符合此模式的片段',
      'bdd.operator.notFind': '不得包含符合此模式的片段',
      'bdd.operator.lookingAt': '開頭必須符合',
      'bdd.operator.notLookingAt': '開頭不得符合',
      'bdd.exactScope': '比對整個字串',
      'bdd.searchScope': '在字串中搜尋',
      'bdd.prefixScope': '從字串開頭比對',
      'bdd.method': '方法',
      'bdd.location': '操作 {0} 回應標頭 Location 所指的重新導向網址',
      'bdd.encoding': '編碼方式',
      'bdd.inputLocation.FORM': '表單內容（Form Body）欄位',
      'bdd.inputLocation.QUERY': '查詢參數',
      'bdd.inputLocation.HEADER': '標頭（Header）',
      'bdd.inputLocation.BODY': '本文（Body）',
      'bdd.inputLocation.PATH': '路徑值',
      'bdd.inputLocation.ARGUMENT': '方法引數',
      'bdd.caseValue': '查看案例資料',
      'bdd.openCaseData': '查看完整案例資料',
      'bdd.reviewOnly': '已宣告規則。規格審閱尚未執行。',
      'bdd.verifyMissing': '本次沒有記錄這項檢查的結果。',
      'bdd.verifyNoOccurrence': '沒有可對應的執行情境步驟。',
      'bdd.verifySkipped': '此步驟已略過，沒有檢查結果。',
      'bdd.notDeclared': '未宣告',
      'bdd.invalid': '無法評估此項比對。',
      'bdd.passed': '通過',
      'bdd.failed': '失敗',
      'bdd.opaqueChecks': '此處沒有宣告操作檢查。其他 Java 斷言仍以原始碼為準。',
      'bdd.regexFlags': '模式行為',
      'bdd.patternSource': '模式輸入',
      'bdd.left': '觀察值',
      'bdd.right': '比較值',
      'bdd.failurePoint': '失敗位置',
      'bdd.source': 'Java 原始碼與呼叫位置',
      'bdd.sourceUnavailable': 'Java 原始碼無法使用。',
      'bdd.noValue': '此路徑沒有可用的案例值。',
      'bdd.resultStatus.PASSED': '通過',
      'bdd.resultStatus.FAILED': '失敗',
      'bdd.resultStatus.INVALID': '無法評估',
      'bdd.resultStatus.SKIPPED': '略過',
      'bdd.expectedCheck': '預期值檢查',
      'bdd.observed': '觀察值',
      'bdd.expectedValue': '預期值',
      'bdd.backToOperation': '返回操作 {0}',
      'bdd.sourceDetails': 'Java',
      'bdd.sourceCodeRegion': 'Java 原始碼',
      'bdd.noOperationResult': '本次沒有記錄這項宣告操作的結果。',
      'bdd.failureActual': '實際觀察到 {0}',
      'bdd.failureExpected': '預期為 {0}',
      'bdd.failedComparison': '記錄的比對未通過。',
      'bdd.failureStep': '記錄於第 {0} 個 BDD 步驟',
      'bdd.failureCase': '案例 {0} · {1}',
      'bdd.failureReference': '參照值',
      'bdd.failurePattern': 'Java 模式',
      'bdd.failureCheck': '檢查 {0} 未通過',
      'bdd.failureRule': '宣告規則',
      'bdd.failureCouldNotEvaluate': '無法評估。',
      'bdd.failureMismatch': '不符合：實際值與預期值不同。',
      'bdd.failureWholeValue': '整個觀察值',
      'bdd.failureGroup': '預期群組',
      'bdd.noteResultLink': '查看本次結果',
      'bdd.failureDiagnostic.OBSERVED_OPERAND_MISSING': '找不到要檢查的欄位。',
      'bdd.failureDiagnostic.COMPARISON_OPERAND_MISSING': '找不到用來比較的欄位。',
      'bdd.failureDiagnostic.NON_BLANK_OPERAND_NOT_STRING': '要檢查的值必須是 JSON 字串。',
      'bdd.failureDiagnostic.PATTERN_INPUT_MISSING': '找不到指定的正規表示式。',
      'bdd.failureDiagnostic.REGEX_OPERAND_NOT_STRING': '接受正規表示式檢查的欄位值必須是 JSON 字串。',
      'bdd.failureDiagnostic.PATTERN_NOT_STRING': '指定的正規表示式必須是 JSON 字串。',
      'bdd.failureDiagnostic.INVALID_REGEX_SYNTAX': 'Java 正規表示式的語法有誤。',
      'bdd.failureDiagnostic.INVALID_REGEX_FLAGS': 'Java 正規表示式旗標有誤。',
      'bdd.pattern': '模式',
      'bdd.noExpectedValue': '沒有可用的預期值。',
      'bdd.patternJavaSource': 'Java 宣告',
      'bdd.noExternalFlags': '沒有外部旗標 · 預設區分大小寫 · 模式內旗標仍可能生效',
      'bdd.externalFlags': '外部旗標',
      'bdd.caseSensitiveDefault': '預設區分大小寫 · 模式內旗標仍可能生效',
      'bdd.caseInsensitiveFlag': '不區分大小寫旗標 · 模式內旗標可能改變部分效果',
      'bdd.wholeValue': '整個值',
      'bdd.expectedStatus': '預期狀態 {0}',
      'bdd.actual': '實際',
      'bdd.expectedValueLabel': '預期',
      'visibility.hidden': '審閱者案例', 'visibility.public': '公開案例',
      'method.source': '驗收方法原始碼', 'method.unavailable': '驗收方法原始碼無法使用。',
      'inputs': '案例輸入', 'expectedResult': '預期結果', 'case.expectedData': '完整預期結果', 'case.completeData': '完整案例資料', 'case.otherInputs': '其他案例輸入', 'case.otherExpected': '其他預期群組', 'common.none': '無',
      'property.declarations': 'Property 宣告', 'property.tries': '{0} 次嘗試，最多 {1} 次捨棄與 {2} 次縮減。', 'property.details': 'Property 原始碼與技術細節',
      'advisory.heading': '契約品質提醒', 'advisory.description': '這些僅供審閱者閱讀的觀察不會阻擋流程。它們不會新增業務規則、改變執行結果或修改 Gate。', 'advisory.for': '適用於', 'advisory.publicRows': '公開資料列：{0}。', 'advisory.reviewerRows': '審閱者資料列：{0}。',
      'review.noRows': '沒有記錄型別案例資料列。', 'review.caseHeading': '案例 {0}', 'review.caseData': '案例資料與 Java 原始碼', 'review.classReferences': '類別參考資料', 'review.javaSources': 'Java 原始碼宣告',
      'queryFiles.review': '本次辨識到的測試查詢檔', 'queryFiles.verification': '與封印一致的測試查詢檔', 'queryFiles.neutral': '測試查詢檔', 'queryFiles.fileSteps': '{0}，{1}', 'queryFiles.stepOne': '步驟 {0}', 'queryFiles.stepMany': '步驟 {0}', 'queryFiles.unconfirmedOne': '步驟 {0} 有查詢尚未確認對應的測試檔案', 'queryFiles.unconfirmedMany': '步驟 {0} 有查詢尚未確認對應的測試檔案',
      'queryFiles.note': '這些是公開測試檔案參照，不代表查詢已執行。',
      'review.schema': '結構化資料模型', 'review.column': '欄位', 'review.type': '型別', 'review.nullable': '可空', 'review.description': '說明', 'review.rule': '規則', 'review.default': '預設值', 'review.generation': '產生方式', 'review.yes': '是', 'review.no': '否', 'review.unspecified': '未指定', 'review.constraints': '{0} 的約束', 'review.constraint': '約束', 'review.kind': '種類', 'review.columns': '欄位', 'review.references': '參照', 'review.PRIMARY_KEY': '主鍵', 'review.UNIQUE': '唯一', 'review.FOREIGN_KEY': '外鍵', 'review.sharedTables': '共用資料表定義', 'review.usedBy': '參照此資料表的規格',
      'review.examples': '案例對照（尚未執行）', 'review.commonScenario': '編譯器提供的共同情境', 'review.exampleCaseId': '案例識別碼', 'review.exampleVisibility': '可見性', 'review.inputGroup': '案例輸入', 'review.expectedGroup': '預期結果', 'review.publicCase': '公開案例', 'review.reviewerCase': '審閱者案例', 'review.missing': '此資料列未提供',
      'review.notice': '規格已備妥，尚未執行', 'review.outline': '本頁內容', 'review.outlineNav': '頁面導覽', 'review.advisories': '提醒',
      'review.classes': 'Java 驗收類別', 'review.classIndex': '規格審閱索引', 'review.classContext': '功能背景', 'review.methodContext': '情境背景與參考範例', 'review.stepSource': '步驟原始碼', 'review.stepUnavailable': '步驟原始碼無法使用。', 'review.expandCode': '查看程式碼範例', 'review.classMethodDescription': '這個驗收條件的驗收方法原始碼。', 'review.headingLink': '章節：{0}', 'review.captionLink': '資料表：{0}', 'verification.scopeFromClass': 'Java 驗收類別 {0}',
      'gate.evidenceUnavailable': '本次執行證據無法使用。', 'gate.canonicalReason': '本次執行證據記錄的原始原因：{0}',
      'comparison.heading': '已記錄的比對結果', 'comparison.scope': '這裡只列出檢查失敗時記錄的差異。未出現在比對中的規則，無法從這份清單判定是否已檢查。', 'comparison.boundTo': '由下列步驟記錄比對', 'comparison.expected': '預期', 'comparison.path': '檢查欄位', 'comparison.difference': '差異類型', 'comparison.actual': '實際', 'comparison.missingValue': '缺少', 'comparison.kind.CHANGED': '兩邊的值不同', 'comparison.kind.MISSING_EXPECTED': '實際結果缺少預期欄位', 'comparison.kind.UNEXPECTED_ACTUAL': '實際結果多出未預期欄位',
      'stepData.heading': '傳入步驟的值', 'stepData.arguments': '傳入下列步驟的技術資料：',
      'case.publicRule': '驗收條件', 'case.scenario': '情境與執行步驟', 'case.executionDetails': '查看情境與執行細節', 'case.failedStep': '失敗或最後到達的步驟', 'case.noStep': '沒有到達任何情境步驟。', 'case.operationStepsMissing': '這筆公開驗收案例在 JUnit 中通過，但缺少本次的操作步驟紀錄。', 'case.completeExpected': '查看完整預期結果', 'case.completeData': '完整案例資料', 'case.otherInputs': '其他案例輸入', 'case.otherExpected': '其他預期群組', 'case.rawFailure': '查看原始失敗與技術中繼資料', 'case.technicalDetails': '查看技術資料', 'case.noRawFailure': '沒有記錄原始失敗。', 'case.expectedConsumption': '預期值使用狀態', 'case.noCurrentRows': '此區域沒有可用的本次資料列。',
      'property.none': '此範圍沒有適用的 Property 宣告。', 'property.results': '已完成 {0}／{1} 個要求的產生輸入；被捨棄的輸入：{2} 個。', 'property.failed': '有一個產生輸入違反此 Property，因此本次檢查提早停止。', 'property.original': '原始反例', 'property.shrunk': '簡化後反例', 'property.replay': '重播權杖', 'property.discarded': '被捨棄的產生器輸入', 'property.discardedReason': '這個輸入不符合本次執行的產生輸入範圍。', 'property.previous': '上一頁', 'property.next': '下一頁', 'property.page': '第 {0} 頁，共 {1} 頁',
      'acResults.publicAcceptance': '公開驗收', 'acResults.hiddenTests': '隱藏測試', 'acResults.expectedResult': '預期結果檢查', 'acResults.propertyTesting': '性質導向測試', 'acResults.mutationTesting': '突變測試', 'acResults.passed': '通過', 'acResults.failed': '發現問題', 'acResults.incomplete': '無法評估', 'acResults.disabled': '已停用', 'acResults.notApplicable': '不適用', 'acResults.comparisonCompleted': '已完成比對', 'acResults.recordedReason': '記錄原因：{0}', 'acResults.publicCases': '公開驗收案例', 'acResults.hiddenCases': '隱藏測試案例',
      'safeguard.disabled': '封印中的驗證政策已停用這項防護。', 'safeguard.notApplicable': '目前選定範圍內，這個 AC 沒有適用於此防護的宣告。', 'safeguard.reason.CASE_FAILED': '至少一個案例的實際結果不符合驗收預期。', 'safeguard.reason.ALL_CASES_PASSED': '所有已記錄案例的結果都符合驗收預期。', 'safeguard.reason.NARRATIVE_RECORD_MISSING': 'JUnit 已通過這筆公開驗收案例，但缺少本次的操作步驟紀錄。', 'safeguard.reason.NO_CASE_EVIDENCE': '本次執行沒有這個 AC 的案例結果。', 'safeguard.reason.EXPECTED_COMPARISON_MISSING': '本次執行未記錄已撰寫的預期結果是否與實際結果進行比對。', 'safeguard.reason.EXPECTED_NOT_COMPARED': '驗收程式取得了已撰寫的預期結果，但沒有拿它與實際結果比對。', 'safeguard.reason.EXPECTED_COMPARISON_COMPLETED': '所有已撰寫的預期結果都已與實際結果比對。這只表示有執行比對，不代表兩者相同；是否相同請看「公開驗收」與下方差異。', 'safeguard.reason.NO_EXPECTED_RESULT': '這個 AC 沒有已撰寫的預期結果可供比對。', 'safeguard.reason.PROPERTY_COUNTEREXAMPLE': '有一個產生的輸入違反已撰寫的 Property 規則。', 'safeguard.reason.PROPERTY_EVIDENCE_INCOMPLETE': '性質導向測試沒有產生完整的本次執行證據。', 'safeguard.reason.PROPERTY_COMPLETED': '所有已完成的產生輸入都符合已撰寫的 Property 規則。', 'safeguard.reason.NO_PROPERTY': '這個 AC 在目前範圍內沒有 Property 宣告。', 'safeguard.reason.MUTATION_BASELINE_FAILED': '公開驗收沒有提供通過的本次執行基準，因此無法用突變測試評估這個 AC。', 'safeguard.reason.MUTATION_EVIDENCE_UNAVAILABLE': '本次執行沒有提供可用來評估這個 AC 的可信突變測試基礎。', 'safeguard.reason.MUTATION_PREPARATION_AMBIGUOUS': '突變測試在準備階段停止，因為無法區分選定與未選定的驗收方法。', 'safeguard.reason.MUTATION_ORIGINAL_PROGRAM_FAILED': 'PIT 在測試原始程式時中止，因此無法評估突變測試。', 'safeguard.reason.MUTATION_NO_MUTANTS': 'PIT 已完成，但沒有產生突變，因此無法評估這個 AC。', 'safeguard.reason.NO_MUTATION_ATTRIBUTED': '本次執行沒有突變被精確歸因到這個 AC。', 'safeguard.reason.MUTATION_ATTRIBUTION_GAP': '本次執行沒有突變被精確歸因到這個驗收方法。', 'safeguard.reason.MUTATION_NOT_DETECTED': '這條規則的公開驗收方法至少漏掉了一項可對應到它的變更。', 'safeguard.reason.MUTATION_DETECTED': '每筆歸因突變都被這個 AC 偵測到。', 'safeguard.reason.GATE_RECORDED': '依據可信的本次執行證據，目前無法評估這項防護。',
      'mutation.intro': '突變測試用於評估公開驗收能否辨識正式程式中的模擬錯誤。ToppleCat 會保持這個 AC 的公開驗收不變，只改動正式程式後重新執行驗收。', 'mutation.technicalDetails': '突變測試技術證據', 'mutation.pitStatus': 'PIT 狀態', 'mutation.detected': '已偵測', 'mutation.mutants': '突變體', 'mutation.profile': 'PIT {0}，受管理設定檔 {1}。', 'mutation.global': 'PIT producer 結果', 'mutation.detectedCount': '{0} 個 producer 突變體至少被一項測試偵測到。', 'mutation.globalMeaning': '這個 PIT 全域觀察不代表每個驗收方法都偵測到每個突變體。', 'mutation.producerCounts': '{0} 個 producer 突變體；{1} 個獲得唯一歸因；{2} 個未歸因。', 'mutation.operatorIds': '受管理運算子 ID', 'mutation.rawOutcomes': '原始 producer 結果', 'mutation.perAc': '每個 AC 的歸因突變評估', 'mutation.perAcMeaning': '每個選定 AC 只透過自己的公開驗收方法評估；其他 AC 不能提供偵測信用。', 'mutation.ac': 'AC', 'mutation.covered': '已歸因', 'mutation.detectedByMethod': '被這個 AC 偵測', 'mutation.rawFindings': '原始 PIT 發現', 'mutation.mutant': '突變體 {0}', 'mutation.mutator': 'Mutator {0}。已偵測：{1}。', 'mutation.coveringTests': 'coveringTests', 'mutation.killingTests': 'killingTests', 'mutation.succeedingTests': 'succeedingTests',
      'problems.defaultGate': '這個 Gate 在這次執行記錄為 {0}。', 'problems.hiddenCase': '這個審閱者案例在執行情境時發現問題。', 'problems.publicCase': '這個公開案例在執行情境時發現問題。', 'problems.heading': '問題摘要', 'problems.noEvidence': '本次執行沒有足夠資料完成驗證。', 'problems.none': '本次驗證沒有需要處理的問題。', 'problems.failedWithoutDetails': '本次驗證發現問題，但沒有記錄個別詳細資訊。',
      'verification.title': '驗證報告', 'verification.pass': '驗證通過', 'verification.fail': '驗證發現問題', 'verification.incomplete': '驗證資料不完整', 'verification.aggregate': '{0} 個選定 AC：{2} 個通過、{3}、{4} 個無法完成評估。', 'verification.aggregateProblemOne': '{0} 個發現問題', 'verification.aggregateProblemMany': '{0} 個發現問題', 'verification.allPublicCasesPassed': '{0} 筆公開驗收案例全部通過。', 'verification.onePublicCasePassed': '公開驗收案例通過。', 'verification.publicCasesPassed': '{0}／{1} 筆公開驗收案例通過。', 'verification.unattributedPublicFailure': '公開驗收回報整體執行失敗，但沒有可歸因到個別案例的結果。', 'verification.mutationPreparationFailed': '突變測試在準備階段停止，因為無法區分選定與未選定的驗收方法。', 'verification.mutationOriginalProgramFailed': 'PIT 在測試原始程式時中止，無法評估突變測試。', 'verification.mutationOriginalProgramFailedOne': 'PIT 在測試原始程式時中止，當時有 1 筆測試失敗，無法評估突變測試。', 'verification.mutationOriginalProgramFailedCount': 'PIT 在測試原始程式時中止，當時有 {0} 筆測試失敗，無法評估突變測試。', 'verification.mutationNoMutants': 'PIT 已完成，但沒有產生突變，因此無法評估契約。', 'verification.mutationUnknown': '突變測試沒有提供可信的本次執行證據，停止階段未知。', 'verification.unavailable': '無法使用', 'verification.run': '執行 ID：{0}。開始：{1}。完成：{2}。', 'verification.fullContract': '完整可執行契約', 'verification.scopeFromAc': '由明確 AC ID 選取', 'verification.scope': '{0}：{1}。隱藏資料列：{2}。Property：{3}。', 'verification.scopeCounts': '{0}。隱藏資料列：{1}。Property：{2}。', 'verification.scopedPass': '這個 PASS 只代表選定的 AC 通過，不代表完整可執行契約通過。', 'verification.filters': '驗證報告篩選器', 'verification.find': '尋找 AC 或案例', 'verification.contractMatchesSeal': '契約完整性已通過：完整可執行契約符合機械封印。', 'verification.contractMismatch': '目前契約與機械封印不符，因此 JUnit 未執行。請檢查已核准的契約與驗證政策。如涉及查詢檔，請檢查受保護的查詢檔。', 'verification.contractUnverified': '本次無法核對契約與機械封印，因此 JUnit 未執行。請檢查封印與必要資源，再確認契約和驗證政策。若有測試查詢檔，請確認每份檔案在測試執行時都只有一個可讀來源。', 'verification.contractIntegrity': '契約完整性', 'verification.publicAcceptance': '公開驗收', 'verification.hiddenTests': '隱藏測試', 'verification.propertyTesting': '性質導向測試', 'verification.mutationTesting': '突變測試', 'verification.outline': '驗證',
      'shell.skipLink': '跳至報告內容', 'shell.outline': '報告大綱'
    }
  };
  const mutationDetailMessages = {
    en: {
      'info.mutationTesting.term': 'Mutation Testing',
      'info.mutationTesting.aria': 'More about Mutation Testing',
      'info.mutationTesting.description': "ToppleCat temporarily simulates small changes to production code and reruns this AC's unchanged public acceptance. A missed change does not prove the original production code is wrong.",
      'info.attributedChanges.term': 'attributed changes',
      'info.attributedChanges.aria': 'More about attributed changes',
      'info.attributedChanges.description': 'Only simulated changes exactly associated with this AC\'s public Acceptance Method count here. Another AC detecting a change does not give this AC detection credit.',
      'info.undetectedMutation.term': 'Undetected mutation',
      'info.undetectedMutation.aria': 'More about an undetected mutation',
      'info.undetectedMutation.description': 'This record has no exact detection by this AC. PIT status and cross-AC evidence below explain what is known.',
      'info.originalSourceLine.term': 'Original source line',
      'info.originalSourceLine.aria': 'More about the original source line',
      'info.originalSourceLine.description': 'This is the original production line used to locate the relevant logic, not necessarily the changed program text.',
      'info.descriptor.term': 'Descriptor',
      'info.descriptor.aria': 'More about the descriptor',
      'info.descriptor.description': 'A JVM method signature used for exact technical location. Ordinary reading does not require it.',
      'mutation.summary': 'This AC was assessed against {0} {1}: {2} detected, {3} undetected.',
      'mutation.cardTitle': '{0} {1}',
      'mutation.whatChanged': 'What changed?',
      'mutation.exactReplacement': 'The operator changed from {0} to {1}.',
      'mutation.reportedDescription': 'Reported mutation description: {0}.',
      'mutation.noExactReplacement': 'ToppleCat cannot safely state an exact before/after replacement from the available source context.',
      'mutation.whereChanged': 'Where?',
      'mutation.productionClass': 'Production class: {0}',
      'mutation.sourceFile': 'Source file: {0}',
      'mutation.method': 'Method: {0}',
      'mutation.descriptor': 'Descriptor: {0}',
      'mutation.line': 'Line: {0}',
      'mutation.originalLine': 'Original source line',
      'mutation.rawCoordinates': 'Mutation coordinates and selector relations',
      'mutation.block': 'Bytecode block: {0}',
      'mutation.bytecodeIndex': 'Bytecode index: {0}',
      'mutation.attributedAc': 'Attributed Acceptance Conditions',
      'mutation.detectedAc': 'Detected by Acceptance Conditions',
      'mutation.noLocation': 'PIT did not provide a unique source location for this mutation.',
      'mutation.whatHappened': 'What happened?',
      'mutation.crossAc': 'PIT reported KILLED. Another rule detected the change. This rule missed it.',
      'mutation.survivedEvidence': 'PIT reported SURVIVED. None of the covering tests detected this change.',
      'mutation.timeoutEvidence': 'PIT reported TIMED_OUT. Execution exceeded its time limit. This result cannot establish whether the rule passed.',
      'mutation.otherEvidence': 'PIT reported {0}. There is no record of this rule detecting the change.',
      'mutation.killedUnknownEvidence': 'PIT reported KILLED. The evidence does not identify a matching acceptance rule that detected this change.',
      'mutation.reportSummary': 'PIT recorded {0} changes. Of these, {1} could be linked to acceptance rules. The rules missed {2} distinct changes, for a total of {3} missing detections. The same change can appear under several rules.',
      'mutation.reportAllDetected': 'PIT recorded {0} changes. Of these, {1} were linked to acceptance rules. Each linked change was detected by every rule that covered it.',
      'mutation.reportUnlinked': 'PIT recorded {0} changes. None could be linked to a public acceptance rule, so there is no detection result for individual rules.',
      'mutation.shortTotal': 'All',
      'mutation.shortLinked': 'Linked',
      'mutation.shortMissed': 'Missed',
      'mutation.status': 'PIT status',
      'mutation.totalRecords': 'All changes',
      'mutation.attributableRecords': 'Linked to rules',
      'mutation.missedRecords': 'Missed by at least one rule',
      'mutation.countCrossAc': 'Detected by another rule',
      'mutation.countSurvived': 'SURVIVED',
      'mutation.countTimedOut': 'TIMED_OUT',
      'mutation.countKilledUnknown': 'KILLED without a matching rule',
      'mutation.countOther': 'Other PIT result',
      'mutation.record': 'Change #{0} · {1}'
    },
    'zh-TW': {
      'info.mutationTesting.term': '突變測試',
      'info.mutationTesting.aria': '更多關於突變測試',
      'info.mutationTesting.description': 'ToppleCat 會暫時模擬正式程式的小幅改動，重新執行這個 AC 未改變的公開驗收。沒有偵測到某個改動，不能因此證明原始正式程式有錯。',
      'info.attributedChanges.term': '已歸因改動',
      'info.attributedChanges.aria': '更多關於已歸因改動',
      'info.attributedChanges.description': '這裡只計入精確關聯到這個 AC 公開驗收方法的模擬改動。其他 AC 偵測到改動，也不會讓這個 AC 取得偵測信用。',
      'info.undetectedMutation.term': '未偵測到的突變',
      'info.undetectedMutation.aria': '更多關於未偵測到的突變',
      'info.undetectedMutation.description': '這筆紀錄沒有被這個 AC 精確偵測；下方的 PIT 狀態與跨 AC 證據會說明目前能確認的內容。',
      'info.originalSourceLine.term': '原始碼行',
      'info.originalSourceLine.aria': '更多關於原始碼行',
      'info.originalSourceLine.description': '這是用來定位相關邏輯的原始正式程式碼行，不一定是改動後的程式文字。',
      'info.descriptor.term': '描述子',
      'info.descriptor.aria': '更多關於描述子',
      'info.descriptor.description': '用於精確技術定位的 JVM 方法簽名。一般閱讀不需要理解它。',
      'mutation.summary': '這個 AC 共評估 {0} 個{1}：偵測到 {2} 個，未偵測到 {3} 個。',
      'mutation.cardTitle': '{0} {1}',
      'mutation.whatChanged': '改變了什麼？',
      'mutation.exactReplacement': '運算子從 {0} 改成 {1}。',
      'mutation.reportedDescription': '回報的突變描述：{0}。',
      'mutation.noExactReplacement': '根據目前可取得的原始碼脈絡，ToppleCat 無法安全地說明確切的前後替換。',
      'mutation.whereChanged': '在哪裡？',
      'mutation.productionClass': '正式類別：{0}',
      'mutation.sourceFile': '原始碼檔案：{0}',
      'mutation.method': '方法：{0}',
      'mutation.descriptor': '描述：{0}',
      'mutation.line': '行號：{0}',
      'mutation.originalLine': '原始碼行',
      'mutation.rawCoordinates': '突變位置與選擇器關係',
      'mutation.block': '位元組碼區塊：{0}',
      'mutation.bytecodeIndex': '位元組碼索引：{0}',
      'mutation.attributedAc': '歸因到的驗收條件',
      'mutation.detectedAc': '被哪些驗收條件偵測到',
      'mutation.noLocation': 'PIT 沒有提供這個突變的唯一原始碼位置。',
      'mutation.whatHappened': '發生了什麼？',
      'mutation.crossAc': 'PIT 回報 KILLED。另一條規則偵測到這項變更，這條規則沒有偵測到。',
      'mutation.survivedEvidence': 'PIT 回報 SURVIVED。執行到這段程式的測試都沒有偵測到這項變更。',
      'mutation.timeoutEvidence': 'PIT 回報 TIMED_OUT。執行超過時限，無法據此認定這條規則通過。',
      'mutation.otherEvidence': 'PIT 回報 {0}。沒有證據顯示這條規則偵測到這項變更。',
      'mutation.killedUnknownEvidence': 'PIT 回報 KILLED。有測試偵測到這項變更，但現有紀錄無法對應到確切的驗收規則。',
      'mutation.reportSummary': 'PIT 共記錄 {0} 項變更，其中 {1} 項可對應到驗收規則。有 {2} 項變更至少被一條規則漏掉。各條規則合計列出 {3} 筆未偵測紀錄，同一項變更可能出現在多條規則下。',
      'mutation.reportAllDetected': 'PIT 共記錄 {0} 項變更，其中 {1} 項可對應到驗收規則。每條規則都偵測到自己涵蓋的變更。',
      'mutation.reportUnlinked': 'PIT 共記錄 {0} 項變更，沒有一項能對應到公開驗收規則，因此無法判斷各條規則能否偵測到變更。',
      'mutation.shortTotal': '全部',
      'mutation.shortLinked': '可對應',
      'mutation.shortMissed': '未偵測',
      'mutation.status': 'PIT 狀態',
      'mutation.totalRecords': '全部變更',
      'mutation.attributableRecords': '可對應到規則',
      'mutation.missedRecords': '至少一條規則未偵測',
      'mutation.countCrossAc': '由其他規則偵測到',
      'mutation.countSurvived': 'SURVIVED',
      'mutation.countTimedOut': 'TIMED_OUT',
      'mutation.countKilledUnknown': 'KILLED，無法對應到規則',
      'mutation.countOther': '其他 PIT 結果',
      'mutation.record': '變更 #{0} · {1}'
    }
  };
  const language = String(presentation.language || '');
  const messages = catalogs[language];
  if (!messages) throw new Error('Unsupported ToppleCat report presentation language.');
  const expectedMessageKeys = Object.keys(catalogs.en).sort();
  if (!expectedMessageKeys.every(key => Object.prototype.hasOwnProperty.call(messages, key))) {
    throw new Error('ToppleCat report localization catalog is incomplete.');
  }
  const t = (key, ...values) => {
    const template = messages[key] ?? mutationDetailMessages[language]?.[key];
    if (typeof template !== 'string') throw new Error(`Missing ToppleCat report message: ${key}`);
    return template.replace(/\{(\d+)\}/g, (_whole, index) => String(values[Number(index)] ?? ''));
  };
  const fieldMarkup = (pointer, wholeLabel = t('bdd.failureWholeValue')) => {
    if (!pointer) return `<code>${e(wholeLabel)}</code>`;
    const simplePath = /^\/[A-Za-z_][A-Za-z0-9_]*(?:\/[A-Za-z_][A-Za-z0-9_]*)*$/.test(pointer);
    const label = simplePath ? pointer.slice(1).replace(/\//g, '.') : pointer;
    return `<code title="${e(pointer)}">${e(label)}</code>`;
  };
  const summaryUri = uri => {
    const value = String(uri || '');
    if (/^https?:\/\//i.test(value)) {
      try {
        return new URL(value).pathname || '/';
      } catch {
        return '';
      }
    }
    return value.split(/[?#]/, 1)[0];
  };
  const review = String(data.schemaVersion || '').includes('review');
  const verification = String(data.schemaVersion || '').includes('verification');
  const e = value => String(value ?? '').replace(/[&<>"']/g, character => ({
    '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;'
  })[character]);
  const pretty = value => e(JSON.stringify(value, null, 2));
  const id = value => String(value ?? '').replace(/[^A-Za-z0-9_-]/g, '-');
  const safeHref = raw => /^(https?:|mailto:|#)/i.test(String(raw || '')) ? String(raw) : '';
  const linkKnownReferences = value => value.replace(/(^|[^A-Za-z0-9_-])(AC-[A-Za-z0-9][A-Za-z0-9-]*)(?![A-Za-z0-9_-])/g, (whole, prefix, acId) => {
    const known = (data.acceptanceConditions || []).some(item => item.acId === acId);
    return known ? `${prefix}<a class="ac-reference" href="#review-${id(acId)}">${acId}</a>` : whole;
  });
  let informationOrdinal = 0;
  const informationControl = key => {
    const ordinal = ++informationOrdinal;
    const popoverId = `topplecat-info-${id(key)}-${ordinal}`;
    return `<span class="info-term" data-info-wrapper data-info-key="${e(key)}"><span class="info-term-label">${e(t(`info.${key}.term`))}</span><button type="button" class="info-button" data-info-button aria-expanded="false" aria-controls="${popoverId}" aria-describedby="${popoverId}" aria-label="${e(t(`info.${key}.aria`))}">ⓘ</button><span class="info-popover" data-info-popover id="${popoverId}" role="tooltip" hidden>${e(t(`info.${key}.description`))}</span></span>`;
  };
  const closingBracket = (source, start) => {
    let escaped = false;
    for (let index = start; index < source.length; index += 1) {
      const character = source[index];
      if (escaped) { escaped = false; continue; }
      if (character === '\\') { escaped = true; continue; }
      if (character === ']') return index;
    }
    return -1;
  };
  const authoredLink = (source, start) => {
    if (source[start] !== '[') return null;
    const labelEnd = closingBracket(source, start + 1);
    if (labelEnd < 0 || source[labelEnd + 1] !== '(') return null;
    let index = labelEnd + 2;
    while (/\s/.test(source[index] || '')) index += 1;
    let destination = '';
    if (source[index] === '<') {
      const end = source.indexOf('>', index + 1);
      if (end < 0) return null;
      destination = source.slice(index + 1, end); index = end + 1;
    } else {
      const destinationStart = index; let depth = 0; let escaped = false;
      while (index < source.length) {
        const character = source[index];
        if (escaped) { escaped = false; index += 1; continue; }
        if (character === '\\') { escaped = true; index += 1; continue; }
        if (character === '(') depth += 1;
        if (character === ')') { if (depth === 0) break; depth -= 1; }
        if (depth === 0 && /\s/.test(character)) break;
        index += 1;
      }
      destination = source.slice(destinationStart, index);
    }
    while (/\s/.test(source[index] || '')) index += 1;
    let title = '';
    if (source[index] === '"' || source[index] === "'") {
      const quote = source[index]; const titleStart = ++index; let escaped = false;
      while (index < source.length) {
        if (escaped) { escaped = false; index += 1; continue; }
        if (source[index] === '\\') { escaped = true; index += 1; continue; }
        if (source[index] === quote) break;
        index += 1;
      }
      if (source[index] !== quote) return null;
      title = source.slice(titleStart, index); index += 1;
      while (/\s/.test(source[index] || '')) index += 1;
    }
    if (source[index] !== ')') return null;
    return { end: index + 1, label: source.slice(start + 1, labelEnd), destination, title };
  };
  const inline = source => {
    const protectedParts = [];
    const protect = html => {
      const token = `\u0000${protectedParts.length}\u0000`;
      protectedParts.push(html);
      return token;
    };
    let value = ''; let position = 0;
    while (position < String(source).length) {
      const text = String(source);
      if (text[position] === '`') {
        let run = 1; while (text[position + run] === '`') run += 1;
        const delimiter = '`'.repeat(run); const end = text.indexOf(delimiter, position + run);
        if (end >= 0) {
          value += protect(`<code>${e(text.slice(position + run, end))}</code>`);
          position = end + run; continue;
        }
      }
      if (text[position] === '[') {
        const parsed = authoredLink(text, position);
        if (parsed) {
          const safe = safeHref(parsed.destination);
          const label = e(parsed.label);
          const rendered = safe
            ? `<a href="${e(safe)}"${parsed.title ? ` title="${e(parsed.title)}"` : ''} target="_blank" rel="noopener">${label}</a>`
            : `${label} <code>${e(parsed.destination)}</code>`;
          value += protect(rendered); position = parsed.end; continue;
        }
      }
      value += e(text[position]); position += 1;
    }
    value = linkKnownReferences(value);
    value = value
      .replace(/\*\*([^*]+)\*\*/g, '<strong>$1</strong>')
      .replace(/(?<!\*)\*([^*]+)\*(?!\*)/g, '<em>$1</em>')
      .replace(/_([^_]+)_/g, '<em>$1</em>');
    return value.replace(/\u0000(\d+)\u0000/g, (_all, index) => protectedParts[Number(index)] ?? '');
  };
  const badge = value => `<span class="badge ${e(value)}">${e(value)}</span>`;
  const statusBadge = (status, label) => `<span class="badge ${e(status)}">${e(label)}</span>`;
  const phaseName = phase => t(`phase.${phase in { GIVEN: true, WHEN: true, THEN: true, AND: true } ? phase : 'AND'}`);
  const parsedStep = step => {
    if (typeof step !== 'string') return step || {};
    const match = step.match(/^(Given|When|Then|And)\s+(.*)$/i);
    return match ? { phase: match[1].toUpperCase(), sentence: match[2] } : { phase: 'AND', sentence: step };
  };
  const stepReferences = (step, acId) => {
    const keys = acId ? Object.keys(page.stepSources?.[acId] || {}) : [];
    const index = step.stepId ? keys.indexOf(step.stepId) : -1;
    const link = index < 0 ? '' : `<a href="#review-step-source-${id(acId)}-${index + 1}">${t('review.stepSource')}</a>`;
    const args = step.argumentPointers?.length
      ? `${t('scenario.argument')} ${step.argumentPointers.map(pointer => `<code>${e(pointer)}</code>`).join(' ')}` : '';
    return args || link ? `<span class="step-references">${args}${link}</span>` : '';
  };
  const scenario = (steps, live = false, acId) => {
    const rows = (steps || []).map(parsedStep);
    if (!rows.length) return `<p class="meta">${t('scenario.unavailable')}</p>`;
    return `<div class="scenario" aria-label="${t('scenario.aria')}">${rows.map(step => {
      const phase = step.phase || 'AND'; const shown = previous === phase && phase !== 'AND' ? 'AND' : phase; previous = phase;
      const status = step.status ? ` ${e(step.status)}` : '';
      const duration = live && step.durationNanos ? ` <span class="meta">${(step.durationNanos / 1e6).toFixed(1)} ms</span>` : '';
      return `<div class="scenario-step${status}"><span class="bdd-keyword bdd-${e(phase.toLowerCase())}">${phaseName(phase)}</span><span><span class="bdd-sentence">${inline(String(step.sentence || ''))}${duration}</span>${stepReferences(step, acId)}</span></div>`;
    }).join('')}</div>`;
  };
  // JSON.parse rounds numeric tokens, so scalar renderers must pass their source JSON Pointer here.
  const exactJson = (value, pointer = exactJsonPointers.get(value) || '') => {
    if (typeof value === 'number' && Object.hasOwn(exactJsonValues, pointer)) {
      return exactJsonValues[pointer];
    }
    if (Array.isArray(value)) {
      return `[${value.map((entry, index) => exactJson(entry, `${pointer}/${index}`)).join(',')}]`;
    }
    if (value && typeof value === 'object') {
      return `{${Object.keys(value).map(key =>
        `${JSON.stringify(key)}:${exactJson(value[key], childJsonPointer(pointer, key))}`
      ).join(',')}}`;
    }
    const rendered = JSON.stringify(value);
    return rendered === undefined ? String(value) : rendered;
  };
  const jsonValue = (value, pointer) => exactJson(value, pointer);
  const pointerSegment = value => value.replace(/~/g, '~0').replace(/\//g, '~1');
  const recordedFieldDifferences = (runtime, result) => {
    const comparisons = (runtime?.comparisons || []).filter(row => row.expectedKey === result.expectedKey);
    if (!comparisons.length) return undefined;
    const occurrences = (runtime?.operationResults || []).filter(row =>
      row.kind === 'EXPECTED' && row.checkIndex === -1 && row.operationId === result.operationId
      && row.expectedKey === result.expectedKey);
    if (result.kind !== 'EXPECTED' || result.checkIndex !== -1 || result.status !== 'FAILED'
        || occurrences.length !== 1 || occurrences[0] !== result || comparisons.length !== 1) return null;
    const differences = comparisons[0].differences || [];
    if (!differences.length) return null;
    const key = /^[A-Za-z_$][A-Za-z0-9_$-]*$/.test(result.expectedKey);
    const prefix = key ? `expected.${result.expectedKey}.` : '';
    if (!prefix) return null;
    const selected = [];
    for (const difference of differences) {
      if (difference.kind !== 'CHANGED' || !difference.path?.startsWith(prefix)
          || !/^[A-Za-z_$][A-Za-z0-9_$-]*(?:\.[A-Za-z_$][A-Za-z0-9_$-]*)*$/.test(difference.path.slice(prefix.length))
          || difference.expected === null || difference.actual === null
          || typeof difference.expected === 'object' || typeof difference.actual === 'object') return null;
      const pointer = `/${difference.path.slice(prefix.length).split('.').map(pointerSegment).join('/')}`;
      const valuesPointer = exactJsonPointers.get(difference) || '';
      selected.push({
        record: difference,
        pointer,
        expected: exactJson(difference.expected, childJsonPointer(valuesPointer, 'expected')),
        actual: exactJson(difference.actual, childJsonPointer(valuesPointer, 'actual'))
      });
    }
    return selected;
  };
  const pointerValue = (root, pointer) => {
    if (typeof pointer !== 'string' || !pointer.startsWith('/')) return { present: false };
    const parts = pointer.slice(1).split('/').map(part => part.replace(/~1/g, '/').replace(/~0/g, '~'));
    const first = parts.shift();
    if (first !== 'inputs' && first !== 'expected') return { present: false };
    let value = root[first === 'inputs' ? 'inputs' : 'expected'];
    let valuePointer = childJsonPointer(exactJsonPointers.get(root) || '', first);
    for (const part of parts) {
      valuePointer = childJsonPointer(valuePointer, part);
      if (Array.isArray(value) && /^(0|[1-9]\d*)$/.test(part) && Number(part) < value.length) value = value[Number(part)];
      else if (value && typeof value === 'object' && Object.hasOwn(value, part)) value = value[part];
      else return { present: false };
    }
    return { present: true, value, pointer: valuePointer };
  };

  const checkMeaning = check => {
    const key = ({
      EQUAL: check.negated ? 'bdd.operator.notEqual' : 'bdd.operator.equal',
      NON_BLANK: check.negated ? 'bdd.operator.notNonBlank' : 'bdd.operator.nonBlank',
      MATCHES: check.negated ? 'bdd.operator.notMatches' : 'bdd.operator.matches',
      FIND: check.negated ? 'bdd.operator.notFind' : 'bdd.operator.find',
      LOOKING_AT: check.negated ? 'bdd.operator.notLookingAt' : 'bdd.operator.lookingAt'
    })[check.operator];
    return key ? t(key) : e(check.operator || '');
  };
  const patternFlags = flags => {
    const names = [[1, 'UNIX_LINES'], [2, 'CASE_INSENSITIVE'], [4, 'COMMENTS'], [8, 'MULTILINE'], [16, 'LITERAL'], [32, 'DOTALL'], [64, 'UNICODE_CASE'], [128, 'CANON_EQ'], [256, 'UNICODE_CHARACTER_CLASS']];
    return names.filter(([bit]) => (Number(flags) & bit) === bit).map(([, name]) => name);
  };
  const resultStatus = result => t(`bdd.resultStatus.${result?.status || 'INVALID'}`);
  const diagnosticMarkup = result => {
    const key = `bdd.failureDiagnostic.${result?.diagnostic}`;
    return Object.hasOwn(messages, key) ? `<span class="problem-diagnostic">${t(key)}</span>` : '';
  };
  const evidenceText = value => {
    if (value?.present !== true) return `<span class="bdd-missing">${t('bdd.noValue')}</span>`;
    const pointer = exactJsonPointers.get(value) || '';
    return `<code>${e(jsonValue(value.value, pointer ? `${pointer}/value` : ''))}</code>`;
  };
  const caseBdd = (ac, item, mode, dataAnchor, caseIndex = 0, inlineComparisonRecords = null) => {
    const occurrences = (mode === 'verify' ? (ac.scenarioSteps || []) : (item.scenario || []))
      .map((rawStep, stepIndex) => {
        const step = { ...parsedStep(rawStep) };
        if (mode === 'verify') step.sentence = item.scenarioSentences[stepIndex];
        return step;
      });
    const runtimeSteps = item.steps || [];
    if (!occurrences.length) return `<p class="meta">${t('scenario.unavailable')}</p>`;
    const caseKey = `${id(ac.acId)}-${caseIndex + 1}-${id(item.caseId)}`;
    const operationNumbers = new Map();
    const operationAnchors = new Map();
    const operationStepIndex = new Map();
    let operationNumber = 0;
    occurrences.forEach((step, stepIndex) => (step.operations || []).forEach(operation => {
      operationNumber += 1;
      operationNumbers.set(operation.id, operationNumber);
      operationStepIndex.set(operation.id, stepIndex);
      operationAnchors.set(operation.id, `${mode}-case-${caseKey}-step-${stepIndex + 1}-operation-${operationNumber}`);
    }));
    const inputAnchors = new Map();
    const operationInputs = new Map();
    const operationDeclarations = new Map();
    const nestedGet = (index, operationId, key) => index.get(operationId)?.get(key);
    const nestedSetUnique = (index, operationId, key, value) => {
      let entries = index.get(operationId);
      if (!entries) {
        entries = new Map();
        index.set(operationId, entries);
      }
      entries.set(key, entries.has(key) ? null : value);
    };
    const stepSourceAnchor = stepIndex => `bdd-source-${caseKey}-step-${stepIndex + 1}`;
    const stepHasSource = stepIndex => {
      const step = occurrences[stepIndex];
      const stepSources = page.stepSources?.[ac.acId] || {};
      const methodSource = mode === 'verify' ? ac.stepMethodSources?.[step?.stepId] : stepSources[step?.stepId];
      return Boolean(step?.sourceRef || methodSource);
    };
    occurrences.forEach((step, stepIndex) => (step.operations || []).forEach(operation => {
      const anchor = operationAnchors.get(operation.id);
      const bindings = new Map();
      const anchors = new Map();
      (operation.inputs || []).forEach((binding, index) => {
        bindings.set(binding.name, binding);
        anchors.set(binding.name, `${anchor}-input-${index + 1}`);
      });
      operationInputs.set(operation.id, bindings);
      inputAnchors.set(operation.id, anchors);
      (operation.expected || []).forEach((key, index) => nestedSetUnique(operationDeclarations, operation.id, key, {
        operation,
        stepIndex,
        anchor: `${anchor}-expected-${index + 1}`,
        result: null,
        resultAnchor: null
      }));
    }));
    if (mode === 'verify') {
      const resultByGroup = new Map();
      occurrences.forEach((step, stepIndex) => {
        const runtime = step.stepId && runtimeSteps[stepIndex]?.stepId === step.stepId
          ? runtimeSteps[stepIndex] : null;
        const results = (runtime?.operationResults || []).filter(result => result.kind === 'EXPECTED' && result.checkIndex === -1);
        results.forEach((result, resultIndex) => {
          const declaration = nestedGet(operationDeclarations, result.operationId, result.expectedKey);
          if (!declaration) return;
          if (resultByGroup.has(declaration)) {
            resultByGroup.set(declaration, null);
            return;
          }
          resultByGroup.set(declaration, {
            result,
            runtime,
            anchor: `verify-case-${caseKey}-step-${stepIndex + 1}-expected-${resultIndex + 1}`
          });
        });
      });
      resultByGroup.forEach((entry, declaration) => {
        if (!entry) return;
        declaration.result = entry.result;
        declaration.fieldDifferences = recordedFieldDifferences(entry.runtime, entry.result);
        declaration.resultAnchor = entry.anchor;
      });
    }
    const noteMarkup = note => `<span class="bdd-inline-annotation"><span>${e(note.text)}</span><small>${t('bdd.apiDescriptionSource', e(t(`bdd.noteOrigin.${note.origin}`)))}</small></span>`;
    const operationLink = operationId => {
      const anchor = operationAnchors.get(operationId);
      const number = operationNumbers.get(operationId);
      return anchor && number ? `<a href="#${e(anchor)}">${t('bdd.operationNumber', e(number))}</a>` : e(operationId || '');
    };
    const operationInput = (operationId, name) => {
      const binding = operationInputs.get(operationId)?.get(name);
      const anchor = inputAnchors.get(operationId)?.get(name);
      const input = anchor ? `<a href="#${e(anchor)}"><code>${e(name)}</code></a>` : `<code>${e(name)}</code>`;
      if (!binding) return `${operationLink(operationId)} ${input}`;
      const value = pointerValue(item, binding.jsonPointer);
      const location = binding.in ? t(`bdd.inputLocation.${binding.in}`) : '';
      const shown = value.present ? `<code>${e(jsonValue(value.value, value.pointer))}</code>` : `<span class="bdd-missing">${t('bdd.noValue')}</span>`;
      return `${operationLink(operationId)}${location ? ` <span class="bdd-detail-label">${e(location)}</span>` : ''} ${input} = ${shown}`;
    };
    const patternValue = check => check.patternInput
      ? pointerValue(item, `/inputs/${String(check.patternInput).replace(/~/g, '~0').replace(/\//g, '~1')}`)
      : { present: Object.hasOwn(check, 'pattern'), value: check.pattern, pointer: '' };
    const patternMarkup = (check, stepIndex) => {
      if (!['MATCHES', 'FIND', 'LOOKING_AT'].includes(check.operator)) return '';
      const pattern = patternValue(check);
      const scope = check.operator === 'MATCHES' ? t('bdd.exactScope') : check.operator === 'FIND' ? t('bdd.searchScope') : t('bdd.prefixScope');
      const shown = !pattern.present ? t('bdd.noValue') : typeof pattern.value === 'string' ? pattern.value === '' ? '""' : pattern.value : jsonValue(pattern.value, pattern.pointer);
      const source = check.patternInput ? ` · ${t('bdd.patternSource')} <a class="bdd-data-link" href="#${e(dataAnchor)}"><code>${e(check.patternInput)}</code></a>` : '';
      const flags = patternFlags(check.flags);
      const behavior = flags.length
        ? `${t('bdd.externalFlags')}: ${flags.map(e).join(', ')} · ${t((Number(check.flags) & 2) === 2 ? 'bdd.caseInsensitiveFlag' : 'bdd.caseSensitiveDefault')}`
        : t('bdd.noExternalFlags');
      const javaSource = stepHasSource(stepIndex) ? ` · <a class="bdd-data-link" href="#${e(stepSourceAnchor(stepIndex))}">${t('bdd.patternJavaSource')}</a>` : '';
      return `<span class="bdd-pattern">${e(scope)} <code>${e(shown)}</code> · ${t('bdd.regexFlags')}: ${e(behavior)}${source}${javaSource}</span>`;
    };
    const expectedLeaves = (value, jsonPointer, relativePointer = '', path = '') => {
      if (Array.isArray(value) && value.length) return value.flatMap((entry, index) => expectedLeaves(
        entry, `${jsonPointer}/${index}`, `${relativePointer}/${index}`, `${path}[${index}]`));
      if (value && typeof value === 'object' && !Array.isArray(value) && Object.keys(value).length) return Object.keys(value).sort().flatMap(key => {
        const segment = key.replace(/~/g, '~0').replace(/\//g, '~1');
        const field = /^[A-Za-z_][A-Za-z0-9_-]*$/.test(key) ? (path ? `${path}.${key}` : key) : `${path}[${JSON.stringify(key)}]`;
        return expectedLeaves(value[key], `${jsonPointer}/${segment}`, `${relativePointer}/${segment}`, field);
      });
      return [{ path, pointer: relativePointer, value: exactJson(value, jsonPointer), whole: path === '' }];
    };
    const expectedPathCounts = new Map();
    const pathCountsFor = operation => {
      if (expectedPathCounts.has(operation.id)) return expectedPathCounts.get(operation.id);
      const counts = new Map();
      (operation.expected || []).forEach(key => {
        const value = pointerValue(item, `/expected/${String(key).replace(/~/g, '~0').replace(/\//g, '~1')}`);
        if (!value.present) return;
        expectedLeaves(value.value, value.pointer).forEach(({ path, whole }) => {
          if (!whole) counts.set(path, (counts.get(path) || 0) + 1);
        });
      });
      expectedPathCounts.set(operation.id, counts);
      return counts;
    };
    const expectedResultValue = (evidence, relativePointer) => {
      if (evidence?.present !== true) return { present: false, text: '' };
      let value = evidence.value;
      let pointer = exactJsonPointers.get(evidence) || '';
      pointer = childJsonPointer(pointer, 'value');
      for (const segment of relativePointer
        ? relativePointer.slice(1).split('/').map(part => part.replace(/~1/g, '/').replace(/~0/g, '~'))
        : []) {
        if (value === null || typeof value !== 'object' || !Object.hasOwn(value, segment)) {
          return { present: false, text: '' };
        }
        value = value[segment];
        pointer = childJsonPointer(pointer, segment);
      }
      return { present: true, text: exactJson(value, pointer) };
    };
    const expectedSummary = operation => {
      const groups = (operation.expected || []).map(key => {
        const value = pointerValue(item, `/expected/${String(key).replace(/~/g, '~0').replace(/\//g, '~1')}`);
        return { key, value, fields: value.present ? expectedLeaves(value.value, value.pointer) : [] };
      });
      if (!groups.length) return '';
      const pathCounts = pathCountsFor(operation);
      return `<div class="bdd-expected-groups">${groups.map(group => {
        const declaration = nestedGet(operationDeclarations, operation.id, group.key);
        const anchor = declaration?.anchor;
        const result = declaration?.result;
        const resultAnchor = declaration?.resultAnchor;
        const fieldDifferences = declaration?.fieldDifferences;
        const fields = group.value.present
          ? group.fields.map(({ path, pointer, value, whole }) => {
            const fieldNotes = notesForOperation(operation, operationStepIndex.get(operation.id) ?? 0)
              .filter(note => note.kind === 'EXPECTED' && note.expectedKey === group.key && note.label === pointer);
            const note = fieldNotes.length === 1 ? fieldNotes[0] : null;
            const groupLabel = whole || pathCounts.get(path) > 1
              ? ` <small>${e(group.key)}</small>` : '';
            const inline = note ? noteMarkup(note) : '';
            const expectedEvidence = result?.status === 'FAILED'
              ? expectedResultValue(result.right, pointer) : { present: false };
            const actualEvidence = result?.status === 'FAILED'
              ? expectedResultValue(result.left, pointer) : { present: false };
            const fieldDifference = fieldDifferences?.find(difference => difference.pointer === pointer);
            const declaredExpectedMatches = expectedEvidence.present && expectedEvidence.text === value;
            const differs = fieldDifference && declaredExpectedMatches && actualEvidence.present
              && fieldDifference.expected === expectedEvidence.text && fieldDifference.actual === actualEvidence.text;
            if (differs) inlineComparisonRecords?.add(fieldDifference.record);
            const recordedPair = fieldDifferences === undefined && declaredExpectedMatches && actualEvidence.present
              && actualEvidence.text !== expectedEvidence.text;
            const comparison = differs || recordedPair
              ? `<span${differs ? ' class="bdd-inline-difference"' : ''}><span>${t('bdd.expected')} <code>${e(expectedEvidence.text)}</code></span> <span>${t('bdd.actual')} <code>${e(actualEvidence.text)}</code></span></span>`
              : ` = <code>${e(value)}</code>`;
            return `<div class="bdd-expected-field"><span class="bdd-field-name"><span>${e(path || t('bdd.wholeValue'))}</span>${groupLabel}${inline}</span><span class="bdd-field-value">${comparison}</span></div>`;
          }).join('')
          : `<div class="bdd-expected-field"><span class="bdd-field-name">${e(t('bdd.expected'))}</span><span class="bdd-field-value bdd-missing">${e(t('bdd.noValue'))}</span></div>`;
        const resultLink = resultAnchor
          ? ` <a class="bdd-result-link" href="#${e(resultAnchor)}">${t('bdd.noteResultLink')}</a>` : '';
        const content = `<span class="bdd-expected-label">${t('bdd.expected')}${resultLink}</span>${fields}`;
        return `<div class="bdd-expected-group"${anchor ? ` id="${e(anchor)}"` : ''} data-expected-key="${e(group.key)}" title="${e(group.key)}">${content}</div>`;
      }).join('')}</div>`;
    };
    const summaryNoteIsVisible = (operation, stepIndex, note) => {
      const text = String(note.text || '').trim();
      const sentence = String(occurrences[stepIndex]?.sentence || '').trim();
      const target = String(operation.target || '').trim();
      return text !== target && text.replace(/[.。]$/, '') !== sentence.replace(/[.。]$/, '');
    };
    const operationHeaderMarkup = (operation, stepIndex, context = '') => {
      const number = operationNumbers.get(operation.id);
      const uri = operation.uriFrom
        ? `<a href="#${e(operationAnchors.get(operation.uriFrom) || '')}">${t('bdd.location', e(operationNumbers.get(operation.uriFrom)))}</a>`
        : e(operation.uri || '');
      const method = e(operation.method || '');
      const route = [method, uri].filter(Boolean).join(' ');
      const anchor = operationAnchors.get(operation.id);
      const notes = notesForOperation(operation, stepIndex);
      const summary = notes.find(note => note.kind === 'SUMMARY');
      const summaryMarkup = summary && summaryNoteIsVisible(operation, stepIndex, summary) ? `<span class="bdd-operation-summary">${e(summary.text)} <small>${t('bdd.apiDescriptionSource', e(t(`bdd.noteOrigin.${summary.origin}`)))}</small></span>` : '';
      const declaration = mode === 'review' && notes.find(note => note.interfaceMethod
        && (note.kind !== 'SUMMARY' || summaryMarkup));
      const source = declaration
        ? `<small class="bdd-interface-source">${t('bdd.interfaceSource', `<code>${e(declaration.interfaceMethod)}</code>`)}</small>`
        : '';
      return `<div class="bdd-operation" id="${e(anchor)}" data-operation-id="${e(operation.id)}"><p class="bdd-operation-line"><span class="bdd-operation-number">${e(number)}</span><span><strong>${route}</strong>${operation.target ? `<small>${e(operation.target)}</small>` : ''}${summaryMarkup}${source}</span></p>${context}${operationBodyMarkup(operation, stepIndex)}</div>`;
    };
    const notesForOperation = (operation, stepIndex) => (item.operationNotes || []).filter(note =>
      note.stepIndex === stepIndex && note.stepId === occurrences[stepIndex]?.stepId && note.operationId === operation.id);
    const observedNote = (operationId, pointer) => {
      const matches = (item.operationNotes || []).filter(note => note.kind === 'OBSERVED'
        && note.operationId === operationId && note.label === pointer);
      return matches.length === 1 ? noteMarkup(matches[0]) : '';
    };
    const operationBodyMarkup = (operation, stepIndex) => {
      const number = operationNumbers.get(operation.id);
      const anchor = operationAnchors.get(operation.id);
      const inputs = (operation.inputs || []).map((binding, index) => {
        const value = pointerValue(item, binding.jsonPointer);
        const location = binding.in ? t(`bdd.inputLocation.${binding.in}`) : '';
        const shown = value.present ? `<code>${e(jsonValue(value.value, value.pointer))}</code>` : `<span class="bdd-missing">${t('bdd.noValue')}</span>`;
        const notes = notesForOperation(operation, stepIndex).filter(note => note.kind === 'INPUT' && note.label === binding.name);
        const annotation = notes.length === 1 ? noteMarkup(notes[0]) : '';
        return `<li id="${e(`${anchor}-input-${index + 1}`)}" data-input-location="${e(binding.in || '')}">${location ? `<span class="bdd-detail-label">${e(location)} </span>` : ''}<code>${e(binding.name)}</code>${annotation} = ${shown}</li>`;
      }).join('');
      const inputAssumption = inputs ? `<p class="bdd-input-assumption">${t('bdd.inputDeclaration')}</p>` : '';
      const checks = occurrences.flatMap((step, stepIndex) => (step.checks || []).map((check, checkIndex) => ({ stepIndex, checkIndex, check })))
        .filter(entry => entry.check.operation === operation.id || entry.check.otherOperation === operation.id)
        .map(entry => `<li><a href="#${e(`${mode}-case-${caseKey}-step-${entry.stepIndex + 1}-check-${entry.checkIndex + 1}`)}">${t('bdd.checkLink', entry.checkIndex + 1, entry.stepIndex + 1)}</a></li>`).join('');
      const compactExpected = expectedSummary(operation);
      return `<div class="bdd-operation-body" data-operation-id="${e(operation.id)}" data-operation-number="${e(number)}">${inputAssumption}${inputs ? `<ul class="bdd-operation-values">${inputs}</ul>` : ''}${operation.contentType ? `<p class="bdd-operation-extra">${e(t('bdd.encoding'))} <code>${e(operation.contentType)}</code></p>` : ''}${compactExpected ? `<div class="bdd-operation-expected">${compactExpected}</div>` : ''}${checks ? `<details class="bdd-operation-details"><summary>${t('bdd.checks')}</summary><ul>${checks}</ul></details>` : ''}</div>`;
    };
    const checkExpression = (check, stepIndex) => {
      const left = `${operationLink(check.operation)} ${fieldMarkup(check.field)}${observedNote(check.operation, check.field)}`;
      const right = check.otherInput
        ? operationInput(check.otherOperation, check.otherInput)
        : check.otherOperation ? `${operationLink(check.otherOperation)} ${fieldMarkup(check.otherField)}${observedNote(check.otherOperation, check.otherField)}` : '';
      return `<p class="bdd-check-expression"><span>${left}</span><span>${e(checkMeaning(check))}</span>${right ? `<span>${right}</span>` : ''}${patternMarkup(check, stepIndex)}</p>`;
    };
    const checkMarkup = (step, stepIndex, check, checkIndex, runtime) => {
      const anchor = `${mode}-case-${caseKey}-step-${stepIndex + 1}-check-${checkIndex + 1}`;
      const matches = (runtime?.operationResults || []).filter(result => result.kind === 'CHECK' && result.operationId === check.operation && result.checkIndex === checkIndex);
      const result = matches.length === 1 ? matches[0] : null;
      const note = result
        ? resultStatus(result)
        : runtime?.status === 'SKIPPED' ? t('bdd.verifySkipped')
          : !runtime ? t('bdd.verifyNoOccurrence') : matches.length > 1 ? t('bdd.invalid') : t('bdd.verifyMissing');
      const needsRight = check.operator !== 'NON_BLANK';
      const rightLabel = ['MATCHES', 'FIND', 'LOOKING_AT'].includes(check.operator)
        ? 'bdd.failurePattern'
        : 'bdd.failureReference';
      const values = result ? `<p class="bdd-check-values">${e(t('bdd.actual'))} ${evidenceText(result.left)}${needsRight && result.right ? ` · ${e(t(rightLabel))} ${evidenceText(result.right)}` : ''}</p>` : '';
      return `<div class="bdd-check ${result?.status === 'FAILED' ? 'FAILED' : result?.status === 'INVALID' ? 'INVALID' : result?.status === 'PASSED' ? 'PASSED' : ''}" id="${e(anchor)}">${checkExpression(check, stepIndex)}${mode === 'verify' ? `<p class="bdd-check-status">${e(note)} ${result?.status === 'INVALID' ? diagnosticMarkup(result) : ''}</p>${values}` : ''}</div>`;
    };
    const expectedResultValues = (result, expectedKey, pathCounts) => {
      const resultLeaves = value => {
        if (value?.present !== true) return [{ path: '', pointer: '', value: t('bdd.noValue'), whole: true }];
        const pointer = exactJsonPointers.get(value) || '';
        return expectedLeaves(value.value, pointer ? `${pointer}/value` : '');
      };
      const actual = new Map(resultLeaves(result.left).map(field => [field.pointer, field]));
      const expected = new Map(resultLeaves(result.right).map(field => [field.pointer, field]));
      const pointers = [...new Set([...actual.keys(), ...expected.keys()])];
      return pointers.map(pointer => {
        const actualField = actual.get(pointer);
        const expectedField = expected.get(pointer);
        const path = actualField?.path ?? expectedField?.path ?? '';
        const actualValue = actualField?.value;
        const expectedValue = expectedField?.value;
        const comparison = actualValue === expectedValue && result.status === 'PASSED'
          ? `= <code>${e(actualValue ?? t('bdd.noValue'))}</code>`
          : `· ${t('bdd.expectedValueLabel')} <code>${e(expectedValue ?? t('bdd.noValue'))}</code> · ${t('bdd.actual')} <code>${e(actualValue ?? t('bdd.noValue'))}</code>`;
        const groupName = path === '' || pathCounts.get(path) > 1
          ? ` <small>${e(expectedKey)}</small>` : '';
        return `<div class="bdd-result-field"><span class="bdd-field-name"><code>${e(path || t('bdd.wholeValue'))}</code>${groupName}</span><span class="bdd-field-value">${comparison}</span></div>`;
      }).join('');
    };
    const expectedResultMarkup = (runtime, stepIndex) => (runtime?.operationResults || []).filter(result => result.kind === 'EXPECTED' && result.checkIndex === -1).map((result, resultIndex) => {
      const declaration = nestedGet(operationDeclarations, result.operationId, result.expectedKey);
      if (!declaration) return '';
      const producingOperation = declaration.operation;
      const target = declaration.anchor || operationAnchors.get(producingOperation.id);
      const anchor = `verify-case-${caseKey}-step-${stepIndex + 1}-expected-${resultIndex + 1}`;
      const uri = producingOperation.uriFrom
        ? t('bdd.location', e(operationNumbers.get(producingOperation.uriFrom)))
        : e(producingOperation.uri || '');
      const route = [e(producingOperation.method || ''), uri].filter(Boolean).join(' ');
      const receiver = producingOperation.target && route
        ? ` <small>${e(producingOperation.target)}</small>` : '';
      const routeOrTarget = route || e(producingOperation.target || '');
      const operation = `${t('bdd.operationNumber', e(operationNumbers.get(producingOperation.id)))}${routeOrTarget ? ` <code>${routeOrTarget}</code>` : ''}${receiver}`;
      const operationMarkup = target ? `<a href="#${e(target)}">${operation}</a>` : operation;
      return `<div class="bdd-expected-result ${e(result.status)}" id="${e(anchor)}" data-expected-key="${e(result.expectedKey)}"><p>${operationMarkup}</p><div class="bdd-expected-result-values">${expectedResultValues(result, result.expectedKey, pathCountsFor(producingOperation))}</div><p class="bdd-check-status">${e(resultStatus(result))}</p></div>`;
    }).join('');
    const hasChecks = occurrences.some(step => (step.checks || []).length > 0);
    const assumptions = [
      mode === 'review' && hasChecks ? t('bdd.reviewOnly') : ''
    ].filter(Boolean).join(' ');
    const hasVisibleNotes = occurrences.some((step, stepIndex) => (step.operations || []).some(operation =>
      notesForOperation(operation, stepIndex).some(note => note.kind !== 'SUMMARY' || summaryNoteIsVisible(operation, stepIndex, note))));
    const qualifier = hasVisibleNotes ? `<p class="bdd-declaration-qualifier">${e(t('bdd.apiDescriptionQualifier'))}</p>` : '';
    return `${assumptions ? `<p class="bdd-assumption">${e(assumptions)}</p>` : ''}${qualifier}<section class="case-bdd"><ol class="scenario bdd-case" aria-label="${e(t('scenario.aria'))}">${occurrences.map((step, stepIndex) => {
      const runtime = mode === 'verify' && step.stepId && runtimeSteps[stepIndex]?.stepId === step.stepId ? runtimeSteps[stepIndex] : null;
      const phase = step.phase || 'AND';
      const source = step.sourceRef;
      const stepSources = page.stepSources?.[ac.acId] || {};
      const methodSource = mode === 'verify' ? ac.stepMethodSources?.[step.stepId] : stepSources[step.stepId];
      const sourceId = stepSourceAnchor(stepIndex);
      const argumentPointers = (step.argumentPointers || []).length ? '<p>' + e(t('scenario.argument')) + ' ' + step.argumentPointers.map(pointer => '<code>' + e(pointer) + '</code>').join(' ') + '</p>' : '';
      const sourceMarkup = source || methodSource
        ? `<details class="bdd-source-details" id="${e(sourceId)}"><summary>${t('bdd.sourceDetails')}</summary>${source ? `<p><code>${e(source.file || '')}${source.line ? `:${e(source.line)}` : ''}${source.column ? `:${e(source.column)}` : ''}</code></p>` : ''}${step.stepId ? `<p><code>${e(step.stepId)}</code></p>` : ''}${argumentPointers}${typeof methodSource === 'string' && methodSource ? `<pre class="bdd-source-code" role="region" tabindex="0" aria-label="${e(t('bdd.sourceCodeRegion'))}"><code>${highlight('java', methodSource)}</code></pre>` : `<p class="meta">${t('bdd.sourceUnavailable')}</p>`}</details>`
        : '';
      const operationList = step.operations || [];
      const sentenceContext = `<div class="bdd-step-summary bdd-operation-context"><p class="bdd-sentence">${e(String(step.sentence || ''))}</p>${sourceMarkup}</div>`;
      const operations = operationList.length === 1
        ? operationHeaderMarkup(operationList[0], stepIndex, sentenceContext)
        : operationList.length
          ? `${sentenceContext}${operationList.map(operation => operationHeaderMarkup(operation, stepIndex, '')).join('')}`
        : `<div class="bdd-step-summary"><p class="bdd-sentence">${e(String(step.sentence || ''))}</p>${sourceMarkup}</div>`;
      const checks = (step.checks || []).map((check, checkIndex) => checkMarkup(step, stepIndex, check, checkIndex, runtime)).join('');
      const expected = expectedResultMarkup(runtime, stepIndex);
      return `<li class="scenario-step${runtime?.status ? ` ${e(runtime.status)}` : ''}"><span class="bdd-keyword bdd-${e(phase.toLowerCase())}">${e(phaseName(phase))}</span><div>${operations}${checks}${expected}</div></li>`;
    }).join('')}</ol></section>`;
  };
  const flatten = (value, path = '', pointer = exactJsonPointers.get(value) || '', preserveKeyOrder = false) => {
    if (Array.isArray(value)) return value.length
      ? value.flatMap((item, index) => flatten(item, `${path}[${index}]`, `${pointer}/${index}`, preserveKeyOrder))
      : [[path || 'value', '[]']];
    if (value && typeof value === 'object') {
      const keys = Object.keys(value);
      return keys.length
        ? (preserveKeyOrder ? keys : keys.sort()).flatMap(key => {
          const field = /^[A-Za-z_][A-Za-z0-9_-]*$/.test(key)
            ? (path ? `${path}.${key}` : key) : `${path}[${JSON.stringify(key)}]`;
          const childPointer = childJsonPointer(pointer, key);
          return flatten(value[key], field, childPointer, preserveKeyOrder);
        }) : [[path || 'value', '{}']];
    }
    return [[path || 'value', exactJson(value, pointer)]];
  };
  const values = value => `<dl class="key-values">${flatten(value).map(([path, entry]) => `<div><dt>${e(path)}</dt><dd>${e(entry)}</dd></div>`).join('')}</dl>`;
  const selectedCaseValues = (source, omittedKeys, rootPath) => {
    let entries;
    if (!source || typeof source !== 'object' || Array.isArray(source)) {
      if (omittedKeys.size) return '';
      entries = flatten(source).map(([path, entry]) => [path, entry, `${rootPath}.${path}`]);
    } else {
      const pointer = exactJsonPointers.get(source) || '';
      const keys = Object.keys(source).filter(key => !omittedKeys.has(key));
      if (!keys.length) return Object.keys(source).length || omittedKeys.size ? '' : values(source);
      entries = keys.flatMap(key => {
        const field = /^[A-Za-z_][A-Za-z0-9_-]*$/.test(key) ? key : `[${JSON.stringify(key)}]`;
        return flatten(source[key], field, childJsonPointer(pointer, key), true)
          .map(([path, entry]) => [path, entry, `${rootPath}${path.startsWith('[') ? '' : '.'}${path}`]);
      });
    }
    return `<dl class="key-values">${entries.map(([path, entry, origin]) => `<div><dt title="${e(origin)}">${e(path)}</dt><dd>${e(entry)}</dd></div>`).join('')}</dl>`;
  };
  const javaKeywords = new Set(['abstract','assert','boolean','break','byte','case','catch','char','class','const','continue','default','do','double','else','enum','extends','final','finally','float','for','if','implements','import','instanceof','int','interface','long','native','new','package','private','protected','public','record','return','sealed','short','static','strictfp','super','switch','synchronized','this','throw','throws','transient','try','var','void','volatile','while','yield']);
  const escapedJavaString = value => {
    let html = ''; let literalStart = 0;
    for (let index = 0; index < value.length; index += 1) {
      if (value[index] !== '\\' || index + 1 >= value.length) continue;
      html += e(value.slice(literalStart, index));
      html += `<span class="tok-escape">${e(value.slice(index, index + 2))}</span>`;
      index += 1; literalStart = index + 1;
    }
    return `<span class="tok-string">${html}${e(value.slice(literalStart))}</span>`;
  };
  const tokenHtml = token => {
    if (token.type === 'plain') return e(token.text);
    if (token.type === 'string') return escapedJavaString(token.text);
    return `<span class="tok-${token.type}">${e(token.text)}</span>`;
  };
  const sourceTokens = (source, expression, type) => {
    const tokens = []; let position = 0; let match;
    while ((match = expression.exec(source)) !== null) {
      if (match.index > position) tokens.push({ type: 'plain', text: source.slice(position, match.index) });
      tokens.push({ type: typeof type === 'function' ? type(match[0]) : type, text: match[0] });
      position = match.index + match[0].length;
    }
    if (position < source.length) tokens.push({ type: 'plain', text: source.slice(position) });
    return tokens;
  };
  const javaTokens = source => {
    const tokens = []; let position = 0;
    const push = (type, text) => tokens.push({ type, text });
    while (position < source.length) {
      if (source.startsWith('//', position)) {
        const end = source.indexOf('\n', position); const next = end < 0 ? source.length : end;
        push('comment', source.slice(position, next)); position = next; continue;
      }
      if (source.startsWith('/*', position)) {
        const end = source.indexOf('*/', position + 2); const next = end < 0 ? source.length : end + 2;
        push('comment', source.slice(position, next)); position = next; continue;
      }
      if (source[position] === '"' || source[position] === "'") {
        const quote = source[position]; let next = position + 1;
        while (next < source.length) {
          if (source[next] === '\\') { next += 2; continue; }
          next += 1; if (source[next - 1] === quote) break;
        }
        push('string', source.slice(position, next)); position = next; continue;
      }
      const annotation = source.slice(position).match(/^@[A-Za-z_$][\w$]*(?:\.[A-Za-z_$][\w$]*)*/);
      if (annotation) { push('annotation', annotation[0]); position += annotation[0].length; continue; }
      const identifier = source.slice(position).match(/^[A-Za-z_$][\w$]*/);
      if (identifier) {
        const word = identifier[0];
        push(javaKeywords.has(word) ? 'keyword' : /^[A-Z]/.test(word) ? 'type' : 'plain', word);
        position += word.length; continue;
      }
      push('plain', source[position]); position += 1;
    }
    return tokens;
  };
  // A pure source-to-safe-HTML function: token recognition always precedes escaping and markup.
  const highlight = (language, source) => {
    const raw = String(source || ''); const lang = String(language || '').toLowerCase();
    if (lang === 'java') return javaTokens(raw).map(tokenHtml).join('');
    if (lang === 'json') return sourceTokens(raw, /"(?:\\.|[^"\\])*"(?=\s*:)|-?\b\d+(?:\.\d+)?\b/g, value => value.startsWith('"') ? 'json-key' : 'number').map(tokenHtml).join('');
    if (lang === 'yaml' || lang === 'yml') return sourceTokens(raw, /(^|\n)\s*[\w.-]+:/g, 'yaml-key').map(tokenHtml).join('');
    if (lang === 'sql') return sourceTokens(raw, /--[^\r\n]*|\/\*[\s\S]*?\*\/|'(?:''|[^'])*'|"(?:""|[^"])*"|\b(?:ALTER|ADD|CONSTRAINT|CREATE|TABLE|PRIMARY|KEY|FOREIGN|REFERENCES|UNIQUE|NOT|NULL|DEFAULT|CURRENT_TIMESTAMP|COMMENT|ON|COLUMN|IS|SELECT|FROM|WHERE|INSERT|INTO|UPDATE|DELETE|AND|OR)\b|\b\d+(?:\.\d+)?\b/gi, value => value.startsWith('--') || value.startsWith('/*') ? 'comment' : value.startsWith("'") || value.startsWith('"') ? 'string' : /^\d/.test(value) ? 'number' : 'sql-keyword').map(tokenHtml).join('');
    return e(raw);
  };
  const code = (language, source) => `<pre><code>${highlight(language, source)}</code></pre>`;
  const javadocTags = new Set(['p', 'h1', 'h2', 'h3', 'h4', 'h5', 'h6', 'ul', 'ol', 'li', 'dl', 'dt', 'dd', 'table', 'caption', 'thead', 'tbody', 'tfoot', 'tr', 'th', 'td', 'pre', 'code', 'a', 'em', 'strong', 'b', 'i', 'blockquote', 'br', 'hr']);
  const javadocText = text => e(text).replace(/&amp;(?=(?:#[0-9]+|#x[0-9a-f]+|[A-Za-z][A-Za-z0-9]*);)/gi, '&');
  const javadocInlineTag = (name, value) => {
    if (name === 'code') return `<code>${e(value)}</code>`;
    if (name === 'literal') return e(value);
    const link = value.trim().match(/^(\S+)\s*([\s\S]*)$/);
    const label = link?.[2] || link?.[1] || '';
    return name === 'link' ? `<code>${e(label)}</code>` : e(label);
  };
  const jsonTokens = (target, source) => {
    try { JSON.parse(source); } catch (_error) { return null; }
    const tokens = [];
    const expression = /("(?:\\.|[^"\\])*")|(-?(?:0|[1-9]\d*)(?:\.\d+)?(?:[eE][+-]?\d+)?)|(true|false|null)|([{}\[\],:])|([ \t\r\n]+)/gy;
    let position = 0;
    while (position < source.length) {
      expression.lastIndex = position;
      const match = expression.exec(source);
      if (!match) return null;
      position = expression.lastIndex;
      if (match[5]) continue;
      const raw = match[0];
      tokens.push({
        raw,
        type: match[1] ? 'string' : match[2] ? 'number' : match[3] === 'null' ? 'null' : match[3] ? 'boolean' : match[4]
      });
    }
    if (!tokens.length || !['{', '['].includes(tokens[0].type)) return null;
    target.replaceChildren();
    const stack = [];
    const indent = () => '  '.repeat(stack.length);
    const appendText = value => target.append(document.createTextNode(value));
    const appendToken = (kind, value) => {
      if (!kind) {
        appendText(value);
        return;
      }
      const span = document.createElement('span');
      span.className = `tok-${kind}`;
      span.textContent = value;
      target.append(span);
    };
    for (let index = 0; index < tokens.length; index += 1) {
      const token = tokens[index];
      const previous = tokens[index - 1];
      const next = tokens[index + 1];
      if (token.type === '}' || token.type === ']') {
        const opening = stack.pop();
        if (previous?.type !== opening.open) appendText(`\n${indent()}`);
        appendText(token.raw);
      } else if (token.type === '{' || token.type === '[') {
        appendText(token.raw);
        const container = { open: token.type, close: token.type === '{' ? '}' : ']' };
        stack.push(container);
        if (next?.type !== container.close) appendText(`\n${indent()}`);
      } else if (token.type === ',') {
        appendText(`,\n${indent()}`);
      } else if (token.type === ':') {
        appendText(': ');
      } else {
        const kind = token.type === 'string' ? next?.type === ':' ? 'json-key' : 'string' :
          token.type === 'number' ? 'number' : token.type === 'boolean' || token.type === 'null' ? `json-${token.type}` : '';
        appendToken(kind, token.raw);
      }
    }
    return true;
  };
  const httpRequestLine = /^(GET|POST|PUT|DELETE|HEAD|PATCH|OPTIONS|TRACE|CONNECT) \S+(?: HTTP\/\d(?:\.\d)?)?$/;
  const httpResponseLine = /^HTTP\/\d(?:\.\d)? [1-5]\d\d(?: .*)?$/;
  const httpVersionLine = /^HTTP\/\d(?:\.\d)?(?:\s|$)/;
  const httpHeaderLine = /^[!#$%&'*+.^_`|~0-9a-zA-Z-]+:/;
  const hasSecondMessage = lines => lines.some(line =>
    httpVersionLine.test(line) || (httpRequestLine.test(line) && /\sHTTP\/\d(?:\.\d)?$/.test(line))
  );
  // Only explicitly authored HTTP examples carry this structure. Keep the original fence intact.
  const httpExample = (block, source) => {
    const lines = source.replace(/\r\n/g, '\n').split('\n');
    const start = lines.shift();
    const request = httpRequestLine.test(start);
    if (!request && !httpResponseLine.test(start)) return;
    const separator = lines.indexOf('');
    const headers = separator < 0 ? lines : lines.slice(0, separator);
    const mixed = hasSecondMessage(lines);
    if (!mixed && headers.some(line => !httpHeaderLine.test(line))) return;
    const body = separator < 0 ? '' : lines.slice(separator + 1).join('\n');
    const example = document.createElement('details');
    example.className = 'http-example';
    const disclosureSummary = document.createElement('summary');
    const heading = document.createElement('strong');
    heading.textContent = t(request ? 'http.request' : 'http.response');
    const fixedLabel = document.createElement('span');
    fixedLabel.className = 'meta';
    fixedLabel.textContent = t('http.fixed');
    const content = document.createElement('div');
    content.className = 'http-example-content';
    const summaryLine = document.createElement('code');
    summaryLine.textContent = start;
    disclosureSummary.append(heading, document.createTextNode(' · '), fixedLabel, document.createTextNode(' · '), summaryLine);
    const appendCode = (parent, text, json = false) => {
      const pre = document.createElement('pre');
      const code = document.createElement('code');
      if (!json || !jsonTokens(code, text)) code.textContent = text;
      pre.append(code);
      parent.append(pre);
    };
    if (mixed) {
      const warning = document.createElement('span');
      warning.className = 'http-warning';
      warning.setAttribute('role', 'note');
      warning.textContent = t('http.mixedHint');
      warning.classList.add('http-warning-inline');
      disclosureSummary.append(document.createTextNode(' '), warning);
    } else {
      appendCode(content, start);
      const labels = document.createElement('dl');
      const addGroup = (label, value, json = false) => {
        const term = document.createElement('dt');
        const description = document.createElement('dd');
        term.textContent = t(label);
        if (value) appendCode(description, value, json);
        else {
          const omitted = document.createElement('span');
          omitted.className = 'meta';
          omitted.textContent = t('http.omitted');
          description.append(omitted);
        }
        labels.append(term, description);
      };
      addGroup('http.headers', headers.join('\n'));
      addGroup('http.body', body, Boolean(body));
      content.append(labels);
    }
    const raw = document.createElement('details');
    const summary = document.createElement('summary');
    summary.textContent = t('http.raw');
    raw.append(summary);
    const pre = block.parentElement;
    pre.replaceWith(example);
    example.append(disclosureSummary, content);
    content.append(raw);
    raw.append(pre);
  };
  const renderReviewJavadocEnhancements = () => {
    const acs = data.acceptanceConditions || [];
    const acAnchors = new Map();
    const used = new Set();
    for (const ac of acs) {
      const base = `review-${id(ac.acId)}`;
      let anchor = base;
      let suffix = 2;
      while (used.has(anchor)) anchor = `${base}-${suffix++}`;
      used.add(anchor);
      acAnchors.set(ac.acId, anchor);
    }
    let headingOrdinal = 0;
    let captionOrdinal = 0;
    for (const block of document.querySelectorAll('.javadoc')) {
      for (const table of block.querySelectorAll('table')) {
        let columns = 0;
        for (const row of Array.from(table.rows)) columns = Math.max(columns, row.cells.length);
        if (columns > 3) table.dataset.wideColumns = 'true';
        const wrapper = document.createElement('div');
        wrapper.className = 'javadoc-table-wrap';
        table.parentNode.insertBefore(wrapper, table);
        wrapper.appendChild(table);
      }
      for (const heading of block.querySelectorAll('h1,h2,h3,h4,h5,h6')) {
        heading.id = `javadoc-heading-${++headingOrdinal}`;
      }
      for (const caption of block.querySelectorAll('caption')) {
        caption.id = `javadoc-caption-${++captionOrdinal}`;
      }
      for (const codeBlock of block.querySelectorAll('pre > code')) {
        const source = codeBlock.textContent;
        if (codeBlock.classList.contains('language-http')) {
          httpExample(codeBlock, source);
          continue;
        }
        const formatted = jsonTokens(codeBlock, source);
        if (!formatted && /\b(?:CREATE\s+TABLE|ALTER\s+TABLE|COMMENT\s+ON\s+COLUMN)\b/i.test(source)) codeBlock.innerHTML = highlight('sql', source);
        const pre = codeBlock.parentElement;
        if (pre.textContent.length > 500) {
          const disclosure = document.createElement('details');
          disclosure.className = 'javadoc-code';
          const summary = document.createElement('summary');
          summary.textContent = t('review.expandCode');
          disclosure.append(summary);
          pre.replaceWith(disclosure);
          disclosure.append(pre);
        }
      }
      const walker = document.createTreeWalker(block, NodeFilter.SHOW_TEXT);
      const textNodes = [];
      while (walker.nextNode()) textNodes.push(walker.currentNode);
      for (const textNode of textNodes) {
        if (textNode.parentElement.closest('a,code,pre,script,style')) continue;
        const source = textNode.nodeValue;
        const expression = /(^|[^A-Za-z0-9_-])(AC-[A-Za-z0-9][A-Za-z0-9-]*)(?![A-Za-z0-9_-])/g;
        let match;
        let cursor = 0;
        const fragment = document.createDocumentFragment();
        let changed = false;
        while ((match = expression.exec(source))) {
          const anchor = acAnchors.get(match[2]);
          if (!anchor) continue;
          changed = true;
          fragment.append(document.createTextNode(source.slice(cursor, match.index)));
          const link = document.createElement('a');
          link.className = 'ac-reference';
          link.href = `#${anchor}`;
          fragment.append(document.createTextNode(match[1]));
          link.textContent = match[2];
          fragment.append(link);
          cursor = match.index + match[0].length;
        }
        if (changed) {
          fragment.append(document.createTextNode(source.slice(cursor)));
          textNode.replaceWith(fragment);
        }
      }
    }
    return acAnchors;
  };
  const javadoc = source => {
    const tokens = /\{@(code|literal|link|linkplain)(?:[ \t]|\r?\n)|<(\/?)([a-z][a-z0-9]*)(?=[\s/>])((?:[^<>"']|"[^"<>]*"|'[^'<>]*')*)>/gi;
    const open = [];
    let position = 0;
    let html = '';
    for (let token = tokens.exec(source); token; token = tokens.exec(source)) {
      html += javadocText(source.slice(position, token.index));
      position = tokens.lastIndex;
      if (token[1]) {
        if (token[1].toLowerCase() === 'code' && open[open.length - 1] === 'pre') {
          const preClose = /<\/pre\s*>/ig;
          preClose.lastIndex = position;
          const closingPre = preClose.exec(source);
          const block = closingPre ? source.slice(position, closingPre.index) : '';
          const terminator = block.match(/}[ \t\r\n]*$/);
          const wholeBlockEnd = terminator ? block.length - terminator[0].length : -1;
          if (wholeBlockEnd >= 0) {
            html += javadocInlineTag('code', source.slice(position, position + wholeBlockEnd));
            tokens.lastIndex = position = position + wholeBlockEnd + 1;
            continue;
          }
        }
        let depth = 1;
        let end = position;
        while (end < source.length && depth) {
          const character = source[end++];
          if (character === '{') depth += 1;
          if (character === '}') depth -= 1;
        }
        if (depth) return html + javadocText(source.slice(token.index)) + open.reverse().map(tag => `</${tag}>`).join('');
        html += javadocInlineTag(token[1].toLowerCase(), source.slice(position, end - 1));
        tokens.lastIndex = position = end;
        continue;
      }
      const tag = token[3].toLowerCase();
      if (!javadocTags.has(tag)) {
        html += e(token[0]);
      } else if (token[2]) {
        const start = open.lastIndexOf(tag);
        if (start >= 0) html += open.splice(start).reverse().map(tag => `</${tag}>`).join('');
      } else if (tag === 'a') {
        const destination = token[4].match(/^\s+href\s*=\s*(?:"([^"]*)"|'([^']*)')\s*$/i);
        const href = (destination?.[1] ?? destination?.[2] ?? '').replaceAll('&amp;', '&');
        if (safeHref(href) && !/[\s\u0000-\u001f]/.test(href)) {
          html += `<a href="${e(href)}" rel="noopener">`;
          open.push(tag);
        } else {
          html += e(token[0]);
        }
      } else {
        const codeClass = (tag === 'pre' || tag === 'code')
          ? token[4].match(/^\s+class\s*=\s*(?:"([^"]*)"|'([^']*)')\s*$/i)
          : null;
        const languageClass = codeClass?.[1] ?? codeClass?.[2] ?? '';
        const safeClass = /^language-[A-Za-z0-9_-]+$/.test(languageClass) ? ` class="${e(languageClass)}"` : '';
        html += `<${tag}${safeClass}>`;
        if (tag !== 'br' && tag !== 'hr') open.push(tag);
      }
    }
    return html + javadocText(source.slice(position)) + open.reverse().map(tag => `</${tag}>`).join('');
  };
  const javadocSection = (label, source, heading, typedLinks = false) => source?.trim()
    ? `<section class="javadoc-context"><h${heading}>${t(label)}</h${heading}><div class="javadoc"${typedLinks ? ' data-typed-links="true"' : ''}>${javadoc(source)}</div></section>`
    : '';
  const reviewDocument = source => {
    const tables = source?.tables || [];
    if (!tables.length) return '';
    const wrapTable = (caption, headers, rows, ordinal) => {
      const captionId = `review-document-caption-${ordinal}`;
      return `<div class="javadoc-table-wrap review-document-table" tabindex="0" role="region" aria-labelledby="${captionId}"><table><caption id="${captionId}">${e(caption)}</caption><thead><tr>${headers.map(key => `<th scope="col">${t(key)}</th>`).join('')}</tr></thead><tbody>${rows.map(row => `<tr>${row.map((value, index) => index === 0 ? `<th scope="row">${e(value)}</th>` : `<td>${e(value)}</td>`).join('')}</tr>`).join('')}</tbody></table></div>`;
    };
    let ordinal = 0;
    const rendered = tables.map((table, tableIndex) => {
      const title = table.title || table.name || '';
      const physicalName = table.name || '';
      const sourceColumns = table.columns || [];
      const hasGeneration = sourceColumns.some(column => column.generation);
      const columns = sourceColumns.map(column => [
        column.name || '', column.type || '',
        column.nullable ? t('review.yes') : t('review.no'),
        column.description || '', column.rule == null || column.rule === '' ? t('review.unspecified') : column.rule,
        column.defaultValue == null || column.defaultValue === '' ? t('review.unspecified') : column.defaultValue,
        ...(hasGeneration ? [column.generation || t('review.unspecified')] : [])
      ]);
      const headers = ['review.column', 'review.type', 'review.nullable', 'review.description', 'review.rule', 'review.default'];
      if (hasGeneration) headers.push('review.generation');
      const dictionary = wrapTable(`${physicalName} · ${title}`, headers, columns, ++ordinal);
      const constraints = table.constraints || [];
      const tableAnchor = table.anchor || `review-schema-title-${tableIndex + 1}`;
      const backLinks = (table.referencingSpecs || []).map(spec => `<li><a href="${e(spec.path)}">${e(spec.className)}</a></li>`).join('');
      const navigation = backLinks ? `<nav aria-label="${e(t('review.usedBy'))}"><h4>${t('review.usedBy')}</h4><ul>${backLinks}</ul></nav>` : '';
      if (!constraints.length) return `<section class="review-schema-table"><h3 id="${e(tableAnchor)}">${e(title)}</h3>${dictionary}${navigation}</section>`;
      const rows = constraints.map(constraint => [
        constraint.name || '', t(`review.${constraint.kind}`), (constraint.columns || []).join(', '),
        constraint.referencedTable ? `${constraint.referencedTable} (${(constraint.referencedColumns || []).join(', ')})` : ''
      ]);
      const constraintTable = wrapTable(t('review.constraints', e(title)), ['review.constraint', 'review.kind', 'review.columns', 'review.references'], rows, ++ordinal);
      return `<section class="review-schema-table"><h3 id="${e(tableAnchor)}">${e(title)}</h3>${dictionary}${constraintTable}${navigation}</section>`;
    }).join('');
    return `<section class="review-schema"><h2>${t('review.schema')}</h2>${rendered}</section>`;
  };
  const sharedTableLinks = source => {
    const tables = (source?.tables || []).filter(table => table.sourceClass && table.sourceClass !== page.className);
    if (!tables.length) return '';
    return `<nav aria-label="${e(t('review.sharedTables'))}"><h3>${t('review.sharedTables')}</h3><ul>${tables.map(table => `<li><a href="#${e(table.anchor)}">${e(table.title || table.name)}</a></li>`).join('')}</ul></nav>`;
  };
  const reviewExamples = (acId, caseAnchors) => {
    const examples = page.acceptanceExamples?.[acId];
    if (!examples?.rows?.length) return '';
    const valueColumns = (examples.columns || []).slice(2);
    const groupedHeading = path => {
      const match = path.match(/^(inputs|expected)(?=$|\.|\[)(.*)$/);
      if (!match) return e(path);
      const group = match[1] === 'inputs' ? t('review.inputGroup') : t('review.expectedGroup');
      const leaf = match[2].replace(/^\./, '');
      return `<span class="example-value-group">${e(group)}</span>${leaf ? `<code>${e(leaf)}</code>` : ''}<span class="visually-hidden">${e(path)}</span>`;
    };
    const headings = [e(t('review.exampleCaseId')), e(t('review.exampleVisibility')), ...valueColumns.map(groupedHeading)];
    const rows = examples.rows.map(row => {
      const visibility = row.visibility === 'HIDDEN' ? t('review.reviewerCase') : t('review.publicCase');
      const anchor = caseAnchors[row.caseIndex];
      return `<tr><th scope="row"><a href="#${e(anchor)}">${e(row.caseId)}</a></th><td>${e(visibility)}</td>${row.values.map(value => `<td>${value === null ? e(t('review.missing')) : e(value)}</td>`).join('')}</tr>`;
    }).join('');
    return `<details class="review-examples"><summary>${t('review.examples')}</summary><div class="review-examples-scroll" tabindex="0" role="region" aria-label="${e(t('review.examples'))}"><table><caption class="visually-hidden">${e(t('review.examples'))}</caption><thead><tr>${headings.map(heading => `<th scope="col">${heading}</th>`).join('')}</tr></thead><tbody>${rows}</tbody></table></div></details>`;
  };
  const visibility = value => value === 'HIDDEN' ? `<span class="badge HIDDEN">${t('visibility.hidden')}</span>` : `<span class="badge PUBLIC">${t('visibility.public')}</span>`;
  const method = item => item?.sourceCode ? `<details><summary>${t('method.source')}</summary><p class="meta">${t('review.classMethodDescription')}</p>${item.methodIdentity ? `<p class="technical-meta"><code>${e(item.methodIdentity)}</code>${item.sourceFile ? `, ${e(item.sourceFile)}:${e(item.sourceLine)}` : ''}</p>` : ''}${code('java', item.sourceCode)}</details>` : `<p class="meta">${t('method.unavailable')}</p>`;
  const caseOperations = (ac, item, mode) => (mode === 'verify' ? (ac.scenarioSteps || []) : (item.scenario || []))
    .flatMap(step => parsedStep(step).operations || []);
  const unmappedCaseData = (ac, item, mode, dataAnchor) => {
    const operations = caseOperations(ac, item, mode);
    const boundInputRoots = new Set();
    const boundExpectedGroups = new Set();
    operations.forEach(operation => {
      (operation.inputs || []).forEach(binding => {
        const pointer = binding.jsonPointer || '';
        Object.keys(item.inputs || {}).forEach(key => {
          if (pointer === childJsonPointer('/inputs', key)) boundInputRoots.add(key);
        });
      });
      (operation.expected || []).forEach(key => boundExpectedGroups.add(key));
    });
    const inputs = selectedCaseValues(item.inputs, boundInputRoots, 'inputs');
    const expected = selectedCaseValues(item.expected, boundExpectedGroups, 'expected');
    const inputHeading = operations.length ? t('case.otherInputs') : t('inputs');
    const expectedHeading = operations.length ? t('case.otherExpected') : t('expectedResult');
    const groups = [
      inputs ? `<section class="case-value-group"><h5>${inputHeading}</h5>${inputs}</section>` : '',
      expected ? `<section class="case-value-group expected-values"><h5>${expectedHeading}</h5>${expected}</section>` : ''
    ].filter(Boolean).join('');
    const summary = [inputs ? inputHeading : '', expected ? expectedHeading : ''].filter(Boolean).join(' · ');
    return groups ? `<details class="case-values case-unmapped-data" id="${e(dataAnchor)}" open><summary>${e(summary)}</summary><div class="case-grid">${groups}</div></details>` : '';
  };
  const reviewCase = (item, acId, caseAnchor, caseIndex) => {
    const dataAnchor = `case-values-${caseAnchor}`;
    const operations = caseOperations({ scenarioSteps: item.scenario }, item, 'review');
    const completeData = operations.length ? `<details class="complete-expected" id="${e(dataAnchor)}"><summary>${t('case.completeData')}</summary><h4>${t('inputs')}</h4>${values(item.inputs)}<h4>${t('expectedResult')}</h4>${values(item.expected)}</details>` : '';
    const unboundDataAnchor = `${dataAnchor}-unbound`;
    return `<article class="case-card review-case" id="${e(caseAnchor)}"><header class="review-case-heading"><h4>${t('review.caseHeading', String(caseIndex + 1).padStart(2, '0'))}</h4><small>${visibility(item.visibility)} <code>${e(item.caseId)}</code></small></header>${caseBdd({ acId }, item, 'review', dataAnchor, caseIndex)}${unmappedCaseData({ acId }, item, 'review', unboundDataAnchor)}${completeData}</article>`;
  };
  const queryFilesDisclosure = (item, mode) => {
    const queryFiles = item.queryFiles || { files: [], unconfirmedStepPositions: [] };
    const files = (queryFiles.files || []).map(file => {
      const positions = (file.stepPositions || []).map(position => position + 1);
      const steps = t(positions.length === 1 ? 'queryFiles.stepOne' : 'queryFiles.stepMany', e(positions.join(', ')));
      const displayFilename = [...String(file.filename)].map(character => {
        const codePoint = character.codePointAt(0);
        return /[\p{Cc}\p{Cf}\p{Zl}\p{Zp}]/u.test(character)
          ? `\\u${codePoint.toString(16).padStart(4, '0')}` : character;
      }).join('');
      return `<li>${t('queryFiles.fileSteps', `<code>${e(displayFilename)}</code>`, steps)}</li>`;
    }).join('');
    const unconfirmed = (queryFiles.unconfirmedStepPositions || []).map(position => position + 1);
    if (!files && !unconfirmed.length) return '';
    const heading = files ? t(`queryFiles.${mode}`) : t('queryFiles.neutral');
    const unconfirmedMessage = unconfirmed.length
      ? t(unconfirmed.length === 1 ? 'queryFiles.unconfirmedOne' : 'queryFiles.unconfirmedMany', e(unconfirmed.join(', '))) : '';
    return `<details class="query-file-disclosure"><summary>${heading}</summary><ul>${files}${unconfirmedMessage ? `<li>${unconfirmedMessage}</li>` : ''}</ul><p class="meta">${t('queryFiles.note')}</p></details>`;
  };
  const reviewProperties = properties => !(properties || []).length ? '' : `<section><h4>${t('property.declarations')}</h4>${properties.map(property => `<article class="case-card"><strong>${e(property.title)}</strong><p class="meta"><code>${e(property.methodIdentity)}</code>. ${t('property.tries', e(property.tries), e(property.maxDiscards), e(property.maxShrinks))}</p><details><summary>${t('property.details')}</summary><p class="technical-meta">${e(property.sourceFile)}:${e(property.sourceLine)}</p>${code('java', property.sourceCode)}</details></article>`).join('')}</section>`;
  const advisories = () => !(data.contractQualityAdvisories || []).length ? '' : `<section class="report-section" id="contract-quality-advisories"><h2>${t('advisory.heading')}</h2><p>${t('advisory.description')}</p>${data.contractQualityAdvisories.map(advisory => `<div class="advisory"><p><strong>${e(advisory.ruleCode)}</strong> ${t('advisory.for')} <a href="#review-${id(advisory.acId)}">${e(advisory.acId)}</a></p><p>${e(advisory.expectedPath)}. ${t('advisory.publicRows', e(advisory.publicCount))} ${t('advisory.reviewerRows', e(advisory.hiddenCount))}</p></div>`).join('')}</section>`;
  const reviewStepSources = (acId, sources = {}) => !Object.keys(sources).length ? '' : `<details class="review-step-sources" id="review-step-sources-${id(acId)}"><summary>${t('review.javaSources')}</summary>${Object.entries(sources).map(([identity, source], index) =>
    `<details class="review-step-source" id="review-step-source-${id(acId)}-${index + 1}"><summary>${t('review.stepSource')} <code>${e(identity)}</code></summary>${source ? code('java', source) : `<p class="meta">${t('review.stepUnavailable')}</p>`}</details>`
  ).join('')}</details>`;
  const reviewAc = item => {
    const heading = `<div class="ac-heading"><span class="ac-id">${e(item.acId)}</span><h3>${e(item.title)}</h3></div>`;
    const sources = page.stepSources?.[item.acId] || {};
    const usedAnchors = new Set();
    const caseAnchors = (item.cases || []).map(row => {
      const base = `review-case-${id(item.acId)}-${id(row.caseId)}`;
      let anchor = base;
      let suffix = 2;
      while (usedAnchors.has(anchor)) anchor = `${base}-${suffix++}`;
      usedAnchors.add(anchor);
      return anchor;
    });
    const rows = (item.cases || []).map((row, index) => reviewCase(row, item.acId, caseAnchors[index], index)).join('') || `<p class="meta">${t('review.noRows')}</p>`;
    const context = javadocSection('review.methodContext', page.acceptanceJavadocsHtml?.[item.acId] || page.acceptanceJavadocs?.[item.acId], 4, page.acceptanceDocuments?.[item.acId]?.markdown === true);
    const steps = reviewStepSources(item.acId, sources);
    const technical = `${reviewExamples(item.acId, caseAnchors)}${method(item.method)}${steps}`;
    return `<article class="ac-review" id="review-${id(item.acId)}" data-ac-id="${e(item.acId)}">${heading}${context}${rows}${queryFilesDisclosure(item, 'review')}${reviewProperties(item.properties)}${technical ? `<details class="review-case-data"><summary>${t('review.caseData')}</summary>${technical}</details>` : ''}</article>`;
  };
  const reviewPage = () => {
    const title = reviewIndex ? t('review.classIndex') : page.title;
    document.title = title;
    document.getElementById('title').textContent = title;
    document.getElementById('notice').textContent = t('review.notice');
    if (reviewIndex) {
      const classes = (data.classes || []).map(item => `<li><a href="${e(item.path)}">${e(item.title)}</a> <code>${e(item.className)}</code></li>`).join('');
      document.getElementById('report').innerHTML = `<section class="report-section"><h2>${t('review.classes')}</h2><ul class="review-class-list">${classes}</ul></section>`;
      document.getElementById('outline').hidden = true;
      document.getElementById('main-content').classList.add('review-index');
      return;
    }
    const classReferences = `${sharedTableLinks(page.document)}${reviewDocument(page.document)}`;
    document.getElementById('summary').innerHTML = `<section class="report-intro review-intro"><p><code>${e(page.className)}</code></p>${javadocSection('review.classContext', page.classJavadocHtml || page.classJavadoc, 2, page.document?.markdown === true)}</section>`;
    document.getElementById('report').innerHTML = `<section class="report-section review-material" id="executable-material">${(data.acceptanceConditions || []).map(reviewAc).join('')}${classReferences ? `<details class="review-class-references"><summary>${t('review.classReferences')}</summary>${classReferences}</details>` : ''}</section>${advisories()}`;
    const acAnchors = renderReviewJavadocEnhancements();
    for (const article of document.querySelectorAll('.ac-review[data-ac-id]')) {
      article.id = acAnchors.get(article.dataset.acId);
    }
    const outlineItems = [...document.querySelectorAll('.javadoc h1,.javadoc h2,.javadoc h3,.javadoc h4,.javadoc h5,.javadoc h6,.javadoc caption,.review-schema-table h3,.review-document-table caption,.ac-review')].map(node => {
      if (node.matches('.ac-review')) {
        const acId = node.dataset.acId;
        const title = node.querySelector('.ac-heading h3')?.textContent || '';
        return `<a href="#${e(acAnchors.get(acId))}">${e(acId)}${title ? ` · ${e(title)}` : ''}</a>`;
      }
      const caption = node.matches('caption');
      const label = (caption ? t('review.captionLink', node.textContent) : t('review.headingLink', node.textContent)).trim();
      return `<a href="#${e(node.id)}">${e(label)}</a>`;
    }).join('');
    const outline = document.getElementById('outline');
    outline.setAttribute('role', 'navigation');
    outline.setAttribute('aria-label', t('review.outlineNav'));
    outline.innerHTML = `<a href="../../index.html">${t('review.classIndex')}</a><h2>${t('review.outline')}</h2>${outlineItems}${(data.contractQualityAdvisories || []).length ? `<a href="#contract-quality-advisories">${t('review.advisories')}</a>` : ''}`;
  };
  const gate = name => (data.gates || []).find(item => item.name === name) || { name, verdict: 'INCOMPLETE', reason: t('gate.evidenceUnavailable') };
  const gateCard = item => `<div class="gate-card ${e(item.verdict)}"><p>${badge(item.verdict)} <strong>${e(item.name)}</strong></p>${item.reason ? `<p>${t('gate.canonicalReason', `<code>${e(item.reason)}</code>`)}</p>` : ''}</div>`;
  const failedSteps = item => (item.steps || []).filter(step => step.status === 'FAIL');
  const differenceLabel = kind => t(`comparison.kind.${kind}`);
  const comparisonValue = (value, kind, side, pointer) => {
    if ((kind === 'MISSING_EXPECTED' && side === 'actual') || (kind === 'UNEXPECTED_ACTUAL' && side === 'expected')) return t('comparison.missingValue');
    if (value === undefined) return t('comparison.missingValue');
    const rendered = exactJson(value, pointer);
    return rendered === undefined ? t('comparison.missingValue') : rendered;
  };
  const comparisonTable = entry => {
    const columns = ['path', 'expected', 'actual', 'difference'];
    const label = column => e(t(`comparison.${column}`));
    const headings = columns.map(column => `<th scope="col">${label(column)}</th>`).join('');
    const rows = (entry.differences || []).map(diff => {
      const pointer = exactJsonPointers.get(diff) || '';
      const cells = [
        `<code>${e(diff.path)}</code>`,
        e(comparisonValue(diff.expected, diff.kind, 'expected', `${pointer}/expected`)),
        e(comparisonValue(diff.actual, diff.kind, 'actual', `${pointer}/actual`)),
        e(differenceLabel(diff.kind))
      ];
      return `<tr>${columns.map((column, index) =>
        `<td class="${column}-value" data-label="${label(column)}">${cells[index]}</td>`
      ).join('')}</tr>`;
    }).join('');
    return `<p class="comparison-key">${t('comparison.expected')} <code>${e(entry.expectedKey)}</code></p>
      <div class="table-wrap"><table><thead><tr>${headings}</tr></thead><tbody>${rows}</tbody></table></div>`;
  };
  const comparison = (item, inlineComparisonRecords = null) => {
    const recorded = (item.steps || []).filter(step => step.comparisons?.length);
    if (!recorded.length) return '';
    const differenceRecords = recorded.flatMap(step =>
      step.comparisons.flatMap(entry => entry.differences || []));
    const redundant = inlineComparisonRecords?.size > 0
      && recorded.every(step => step.comparisons.every(entry => entry.differences?.length > 0))
      && inlineComparisonRecords.size === differenceRecords.length
      && differenceRecords.every(difference => inlineComparisonRecords.has(difference));
    const tables = recorded.map(step => `<section class="comparison-step">
      <h5>${t('comparison.boundTo')}${step.sentence ? `<span class="comparison-step-sentence">${e(step.sentence)}</span>` : ''}
        <code>${e(step.stepId)}</code></h5>
      ${step.comparisons.map(comparisonTable).join('')}
    </section>`).join('');
    const content = `<p class="comparison-scope">${t('comparison.scope')}</p>${tables}`;
    return redundant
      ? `<details class="comparison"><summary>${t('comparison.heading')}</summary>${content}</details>`
      : `<section class="comparison"><h4>${t('comparison.heading')}</h4>${content}</section>`;
  };
  const stepData = item => {
    const recorded = (item.steps || []).filter(step => (step.actualArguments || []).length);
    if (!recorded.length) return '';
    return `<section class="step-data"><h4>${t('stepData.heading')}</h4>${recorded.map(step => `<details><summary>${t('stepData.arguments')} <code>${e(step.stepId)}</code></summary>${values(step.actualArguments)}</details>`).join('')}</section>`;
  };
  const lazyCases = new Map();
  const lazyCaseAnchors = new Map();
  const verificationCaseContent = (ac, item, caseIndex) => {
    const caseKey = `${id(ac.acId)}-${caseIndex + 1}-${id(item.caseId)}`;
    const dataAnchor = `complete-expected-${caseKey}`;
    const unboundDataAnchor = `case-data-${caseKey}`;
    const operations = caseOperations(ac, item, 'verify');
    const last = failedSteps(item)[0] || (item.steps || []).filter(step => step.status !== 'SKIPPED').at(-1);
    const failure = last ? `<p><code>${e(last.stepId)}</code> ${e(last.sentence)}</p>` : `<p class="meta">${t('case.noStep')}</p>`;
    const data = unmappedCaseData(ac, item, 'verify', unboundDataAnchor);
    const inlineComparisonRecords = new Set();
    const scenario = caseBdd(ac, item, 'verify', dataAnchor, caseIndex, inlineComparisonRecords);
    const differences = comparison(item, inlineComparisonRecords);
    const readingOrder = operations.length ? `${data}${scenario}${differences}` : `${data}${differences}${scenario}`;
    const hasFailure = item.status !== 'PASS' || Boolean(item.failure);
    const failureDetails = hasFailure ? 'has-failure' : 'neutral';
    const failureSummary = hasFailure ? t('case.rawFailure') : t('case.technicalDetails');
    return `${readingOrder}<p class="case-contract"><strong>${t('case.publicRule')}:</strong> <a href="#verification-${id(ac.acId)}">${e(ac.acId)}: ${e(ac.title)}</a></p><details class="complete-expected" id="${e(dataAnchor)}"><summary>${t('case.expectedData')}</summary><h4>${t('inputs')}</h4>${values(item.inputs)}<h4>${t('expectedResult')}</h4>${values(item.expected)}</details><details class="execution-details" id="execution-${caseKey}"><summary>${t('case.executionDetails')}</summary><h4>${t('case.failedStep')}</h4>${failure}${stepData(item)}</details><details class="raw-failure ${failureDetails}" id="raw-failure-${caseKey}"><summary>${failureSummary}</summary>${item.failure ? `<pre>${e(item.failure)}</pre>` : `<p class="meta">${t('case.noRawFailure')}</p>`}<h5>${t('case.expectedConsumption')}</h5>${values(item.expectedConsumption || {})}</details>`;
  };
  const verificationCase = (ac, item, caseIndex) => {
    const key = JSON.stringify([ac.acId, item.caseId]);
    const caseKey = `${id(ac.acId)}-${caseIndex + 1}-${id(item.caseId)}`;
    const caseAnchor = `case-${caseKey}`;
    lazyCases.set(key, { ac, item, caseIndex, caseAnchor });
    (ac.scenarioSteps || []).forEach((step, stepIndex) => (step.checks || []).forEach((_check, checkIndex) => {
      lazyCaseAnchors.set(`verify-case-${caseKey}-step-${stepIndex + 1}-check-${checkIndex + 1}`, caseAnchor);
    }));
    (item.steps || []).forEach((step, stepIndex) => (step.operationResults || []).filter(result => result.kind === 'EXPECTED' && result.checkIndex === -1).forEach((result, resultIndex) => {
      if (result.operationId && result.expectedKey) lazyCaseAnchors.set(`verify-case-${caseKey}-step-${stepIndex + 1}-expected-${resultIndex + 1}`, caseAnchor);
    }));
    lazyCaseAnchors.set(`complete-expected-${caseKey}`, caseAnchor);
    lazyCaseAnchors.set(`execution-${caseKey}`, caseAnchor);
    lazyCaseAnchors.set(`raw-failure-${caseKey}`, caseAnchor);
    const missingSteps = item.visibility === 'PUBLIC' && item.status === 'PASS' && item.narrativeRecorded === false
      ? `<span>${t('case.operationStepsMissing')}</span>` : '';
    return `<details class="case-card" data-case-id="${e(item.caseId)}" data-case-status="${e(item.status)}" data-search="${e(`${ac.acId} ${ac.title} ${item.caseId}`.toLowerCase())}" data-lazy-case="${e(key)}" id="${e(caseAnchor)}"><summary>${visibility(item.visibility)} <span>${t('review.caseHeading', String(caseIndex + 1).padStart(2, '0'))}</span> <strong>${e(item.caseId)}</strong> ${badge(item.status)} ${missingSteps}</summary><div class="lazy-case-content"></div></details>`;
  };
  const integrityFailed = () => gate('CONTRACT_INTEGRITY').verdict !== 'PASS';
  const contractIntegritySummary = () => {
    const verdict = gate('CONTRACT_INTEGRITY').verdict;
    return verdict === 'PASS'
      ? t('verification.contractMatchesSeal')
      : verdict === 'FAIL'
        ? t('verification.contractMismatch')
        : t('verification.contractUnverified');
  };
  const propertyResults = () => (data.acceptanceConditions || []).flatMap(ac => (ac.properties || []).map(property => `<article class="case-card" id="property-${id(property.methodIdentity)}"><h3>${e(property.title)} ${badge(property.status)}</h3><p class="meta"><code>${e(property.methodIdentity)}</code>. ${t('property.results', e(property.completedTrials), e(property.requestedTrials), e(property.discards))}</p>${property.incompleteReason ? `<p>${e(property.incompleteReason)}</p>` : ''}${property.originalCounterexample ? `<h4>${t('property.original')}</h4>${code('json', property.originalCounterexample.choicesJson)}` : ''}${property.shrunkCounterexample ? `<h4>${t('property.shrunk')}</h4>${code('json', property.shrunkCounterexample.choicesJson)}` : ''}${property.replayToken ? `<p class="meta">${t('property.replay')} <code>${e(property.replayToken)}</code></p>` : ''}</article>`)).join('') || `<p class="meta">${t('property.none')}</p>`;
  const mutationTechnicalDetails = (value, gateValue) => {
    if (!value) return `<details id="mutation-technical-details"><summary>${t('mutation.technicalDetails')}</summary>${gateCard(gateValue)}</details>`;
    const outcome = rows => !rows?.length ? '' : `<div class="table-wrap"><table><thead><tr><th>${t('mutation.pitStatus')}</th><th>${t('mutation.detected')}</th><th>${t('mutation.mutants')}</th></tr></thead><tbody>${rows.map(row => `<tr><td><code>${e(row.status)}</code></td><td>${e(row.detected)}</td><td>${e(row.count)}</td></tr>`).join('')}</tbody></table></div>`;
    const detected = (value.mutations || []).filter(item => item.detected).length;
    return `<details id="mutation-technical-details"><summary>${t('mutation.technicalDetails')}</summary>${gateCard(gateValue)}<p>${t('mutation.profile', `<code>${e(value.pitVersion)}</code>`, `<code>${e(value.managedProfileId)}</code>`)}</p><h3>${t('mutation.global')}</h3><p>${t('mutation.detectedCount', e(detected), e(value.producerMutationCount))}</p><p class="meta">${t('mutation.globalMeaning')}</p><p>${t('mutation.producerCounts', e(value.producerMutationCount), e(value.uniquelyAttributedMutationCount), e(value.unattributedMutationCount))}</p><h3>${t('mutation.operatorIds')}</h3><ul>${(value.managedOperatorIds || []).map(operator => `<li><code>${e(operator)}</code></li>`).join('')}</ul><h3>${t('mutation.rawOutcomes')}</h3>${outcome(value.producerOutcomeCounts)}<h3>${t('mutation.perAc')}</h3><p class="meta">${t('mutation.perAcMeaning')}</p><div class="table-wrap"><table><thead><tr><th>${t('mutation.ac')}</th><th>${t('mutation.covered')}</th><th>${t('mutation.detectedByMethod')}</th></tr></thead><tbody>${(value.assessments || []).map(assessment => `<tr><td>${e(assessment.acId)}</td><td>${e(assessment.coveredMutantCount)}</td><td>${e(assessment.killedByAcceptanceMethodMutantCount)}</td></tr>`).join('')}</tbody></table></div><h3>${t('mutation.rawFindings')}</h3>${(value.mutations || []).map((item, index) => `<article class="case-card"><h4>${t('mutation.mutant', index + 1)}: <code>${e(item.status)}</code></h4><p>${e(item.description)}</p><p class="meta">${t('mutation.mutator', `<code>${e(item.mutator)}</code>`, e(item.detected))}</p><h5>${t('mutation.coveringTests')}</h5><ul>${(item.coveringTests || []).map(selector => `<li><code>${e(selector)}</code></li>`).join('')}</ul><h5>${t('mutation.killingTests')}</h5><ul>${(item.killingTests || []).map(selector => `<li><code>${e(selector)}</code></li>`).join('')}</ul><h5>${t('mutation.succeedingTests')}</h5><ul>${(item.succeedingTests || []).map(selector => `<li><code>${e(selector)}</code></li>`).join('')}</ul></article>`).join('')}</details>`;
  };
  const problems = () => {
    if (data.verdict === 'PASS') return '';
    const gates = integrityFailed()
      ? [gate('CONTRACT_INTEGRITY')]
      : (data.gates || []).filter(item => item.verdict === 'FAIL').concat((data.gates || []).filter(item => item.verdict === 'INCOMPLETE'));
    const caseProblems = integrityFailed() ? [] : (data.acceptanceConditions || []).flatMap(ac => (ac.cases || []).filter(item => item.status === 'FAIL').map(item => ({ ac, item })));
    const all = gates.map(item => `<li><a href="#${item.name === 'CONTRACT_INTEGRITY' ? 'contract-integrity' : item.name === 'JUNIT' || item.name === 'EXPECTED_CONSUMPTION' ? 'public-acceptance' : item.name === 'REVIEWER_JUNIT' ? 'hidden-tests' : item.name === 'PROPERTY' ? 'property-testing' : 'mutation-testing'}">${e(item.name)}</a>: ${item.reason ? t('gate.canonicalReason', `<code>${e(item.reason)}</code>`) : t('problems.defaultGate', e(item.verdict))}</li>`).concat(caseProblems.map(({ ac, item }) => `<li><a href="#case-${id(ac.acId)}-${ac.cases.indexOf(item) + 1}-${id(item.caseId)}">${e(ac.acId)} / ${e(item.caseId)}</a>: ${t(item.visibility === 'HIDDEN' ? 'problems.hiddenCase' : 'problems.publicCase')}</li>`));
    return `<section class="problem-summary" id="problems"><h2>${t('problems.heading')}</h2><ol>${all.join('') || `<li>${t('problems.noEvidence')}</li>`}</ol></section>`;
  };
  const safeguardFor = (ac, name) => (ac.safeguards || []).find(item => item.name === name) || { name, verdict: 'INCOMPLETE', outcome: 'UNABLE_TO_ASSESS', reason: 'GATE_RECORDED', explanation: t('gate.evidenceUnavailable'), technicalGate: '' };
  const safeguardLabel = safeguard => safeguard.outcome === 'COMPARISON_COMPLETED' ? t('acResults.comparisonCompleted') : safeguard.outcome === 'PROBLEM_FOUND' ? t('acResults.failed') : safeguard.outcome === 'PASSED' ? t('acResults.passed') : safeguard.outcome === 'DISABLED' ? t('acResults.disabled') : safeguard.outcome === 'NOT_APPLICABLE' ? t('acResults.notApplicable') : t('acResults.incomplete');
  const safeguardReason = safeguard => t(`safeguard.reason.${safeguard.reason}`);
  const mutationObservationText = observation => {
    if (!observation) return '';
    const integrityVerdict = gate('CONTRACT_INTEGRITY').verdict;
    const mutationVerdict = gate('MUTATION').verdict;
    if (integrityVerdict !== 'PASS' || mutationVerdict !== 'INCOMPLETE') return '';
    if (data.mutationAttribution && observation.kind !== 'COMPLETED_WITHOUT_MUTANTS') return '';
    if (observation.kind === 'PREPARATION_AMBIGUOUS_SELECTED_METHODS') return t('verification.mutationPreparationFailed');
    if (observation.kind === 'ORIGINAL_PROGRAM_COVERAGE_FAILED') {
      if (observation.failedTestCount == null) return t('verification.mutationOriginalProgramFailed');
      if (observation.failedTestCount === 1) return t('verification.mutationOriginalProgramFailedOne');
      return t('verification.mutationOriginalProgramFailedCount', e(observation.failedTestCount));
    }
    if (observation.kind === 'COMPLETED_WITHOUT_MUTANTS') return t('verification.mutationNoMutants');
    if (observation.kind === 'UNKNOWN') return t('verification.mutationUnknown');
    return '';
  };
  const safeguardExplanation = (safeguard, ac) => {
    if (safeguard.verdict === 'DISABLED') return `<p class="safeguard-explanation">${t('safeguard.disabled')}</p>`;
    if (safeguard.verdict === 'NOT_APPLICABLE'
        && safeguard.name === 'PROPERTY_BASED_TESTING' && !(ac.properties || []).length) {
      return `<p class="safeguard-explanation">${t('property.none')}</p>`;
    }
    if (safeguard.verdict === 'NOT_APPLICABLE' && safeguard.reason === 'GATE_RECORDED') {
      return `<p class="safeguard-explanation">${t('safeguard.notApplicable')}</p>`;
    }
    const baseReason = safeguardReason(safeguard);
    const observationText = safeguard.name === 'MUTATION_TESTING'
      ? mutationObservationText(data.mutationObservation) : '';
    const showBaseReason = !observationText || safeguard.reason === 'MUTATION_BASELINE_FAILED';
    const reasonText = showBaseReason ? `<p class="safeguard-explanation">${e(baseReason)}</p>` : '';
    const observation = observationText ? `<p class="safeguard-explanation mutation-observation">${e(observationText)}</p>` : '';
    const recorded = safeguard.reason === 'GATE_RECORDED' && safeguard.explanation
      ? `<p class="meta">${t('acResults.recordedReason', `<code>${e(safeguard.explanation)}</code>`)}</p>` : '';
    return `${reasonText}${observation}${recorded}`;
  };
  const safeguardCard = (ac, name, title, body = '') => {
    const safeguard = safeguardFor(ac, name);
    const heading = name === 'MUTATION_TESTING' ? informationControl('mutationTesting') : e(title);
    return `<section class="ac-safeguard ${e(safeguard.verdict)} outcome-${e(safeguard.outcome)}" id="ac-${id(ac.acId)}-${id(name.toLowerCase())}"><div class="safeguard-heading"><h4>${heading}</h4>${statusBadge(safeguard.verdict, safeguardLabel(safeguard))}</div>${safeguardExplanation(safeguard, ac)}${body}</section>`;
  };
  const casesFor = (ac, visibilityName) => (ac.cases || []).filter(item => item.visibility === visibilityName);
  const casesMarkup = (ac, visibilityName) => {
    const rows = casesFor(ac, visibilityName);
    return rows.length ? rows.map(item => verificationCase(ac, item, ac.cases.indexOf(item))).join('') : `<p class="meta">${t('case.noCurrentRows')}</p>`;
  };
  const discardedInputs = property => {
    const inputs = property.discardedInputs || [];
    if (!inputs.length) return '';
    return `<details class="discarded-inputs"><summary>${t('property.discarded')} (${e(inputs.length)})</summary><p class="meta">${t('property.discardedReason')}</p><ol>${inputs.map(item => `<li data-discard-item>${code('json', item.choicesJson)}</li>`).join('')}</ol><div class="discarded-pages"><button type="button" data-discard-prev>${t('property.previous')}</button><span data-discard-page></span><button type="button" data-discard-next>${t('property.next')}</button></div></details>`;
  };
  const propertyResultsFor = ac => {
    const rows = (ac.properties || []).map(property => {
      const original = property.originalCounterexample
        ? `<h4>${t('property.original')}</h4>${code('json', property.originalCounterexample.choicesJson)}`
        : '';
      const shrunk = property.shrunkCounterexample
        ? `<h4>${t('property.shrunk')}</h4>${code('json', property.shrunkCounterexample.choicesJson)}`
        : '';
      const replay = property.replayToken
        ? `<p class="meta">${t('property.replay')} <code>${e(property.replayToken)}</code></p>`
        : '';
      const incomplete = property.incompleteReason ? `<p>${e(property.incompleteReason)}</p>` : '';
      const failed = property.status === 'FAIL' ? `<p>${t('property.failed')}</p>` : '';
      return `<article class="case-card property-result" id="property-${id(property.methodIdentity)}"><h3>${e(property.title)} ${badge(property.status)}</h3><p class="meta">${t('property.results', e(property.completedTrials), e(property.requestedTrials), e(property.discards))}</p>${failed}${incomplete}${original}${shrunk}${replay}${discardedInputs(property)}</article>`;
    });
    return rows.join('') || (safeguardFor(ac, 'PROPERTY_BASED_TESTING').verdict === 'NOT_APPLICABLE'
      ? '' : `<p class="meta">${t('property.none')}</p>`);
  };
  const mutationCounts = summary => {
    if (!summary) return '';
    const title = t('verification.mutationTesting');
    const message = !summary.attributedRecordCount ? 'mutation.reportUnlinked'
      : !summary.distinctRecordsMissedByAnyAc ? 'mutation.reportAllDetected'
      : 'mutation.reportSummary';
    const explanation = t(message,
      e(summary.producerRecordCount), e(summary.attributedRecordCount),
      e(summary.distinctRecordsMissedByAnyAc), e(summary.totalAcMisses));
    const heading = (label, compact) => `<th scope="col">
      <span class="full-label">${t(`mutation.${label}`)}</span>
      <span class="short-label" aria-hidden="true">${t(`mutation.${compact}`)}</span>
    </th>`;
    const headings = `<th scope="col">${t('mutation.status')}</th>
      ${heading('totalRecords', 'shortTotal')}${heading('attributableRecords', 'shortLinked')}
      ${heading('missedRecords', 'shortMissed')}`;
    const rows = summary.pitStatuses.map(row => `<tr>
      <th scope="row"><code>${e(row.status)}</code></th>
      <td>${e(row.total)}</td><td>${e(row.attributable)}</td><td>${e(row.missedByAtLeastOneAc)}</td>
    </tr>`).join('');
    return `<section class="mutation-reader-summary">
      <h3 id="mutation-counts-heading">${e(title)}</h3><p>${explanation}</p>
      <div class="table-wrap" role="region" aria-labelledby="mutation-counts-heading" tabindex="0">
        <table><thead><tr>${headings}</tr></thead><tbody>${rows}</tbody></table>
      </div>
    </section>`;
  };
  const mutationFor = ac => (data.mutationAttribution?.assessments || []).find(item => item.acId === ac.acId);
  const mutationDetail = item => {
    const exact = item.replacementBefore && item.replacementAfter;
    const changed = exact
      ? `<p>${t('mutation.exactReplacement', `<code>${e(item.replacementBefore)}</code>`, `<code>${e(item.replacementAfter)}</code>`)}</p>`
      : `<p>${t('mutation.reportedDescription', `<code>${e(item.description)}</code>`)}</p><p class="meta">${t('mutation.noExactReplacement')}</p>`;
    const location = [
      item.mutatedClass ? t('mutation.productionClass', `<code>${e(item.mutatedClass)}</code>`) : '',
      item.sourceFile ? t('mutation.sourceFile', `<code>${e(item.sourceFile)}</code>`) : '',
      item.mutatedMethod ? t('mutation.method', `<code>${e(item.mutatedMethod)}</code>`) : '',
      item.methodDescription ? `${informationControl('descriptor')}: <code>${e(item.methodDescription)}</code>` : '',
      item.lineNumber != null ? t('mutation.line', `<code>${e(item.lineNumber)}</code>`) : ''
    ].filter(Boolean).map(line => `<li>${line}</li>`).join('');
    const source = item.originalSourceLine
      ? `<h6>${informationControl('originalSourceLine')}</h6>${code('java', item.originalSourceLine)}`
      : '';
    const evidence = item.classification === 'KILLED_BY_OTHER_AC' ? t('mutation.crossAc')
      : item.classification === 'SURVIVED' ? t('mutation.survivedEvidence')
      : item.classification === 'TIMED_OUT' ? t('mutation.timeoutEvidence')
      : item.classification === 'KILLED_WITHOUT_MATCHED_AC' ? t('mutation.killedUnknownEvidence')
      : t('mutation.otherEvidence', e(item.pitStatus));
    return `<article class="undetected-mutation" data-mutation-ordinal="${e(item.ordinal)}"><h5>${t('mutation.record', e(item.ordinal), e(item.pitStatus))} ${informationControl('undetectedMutation')}</h5><h6>${t('mutation.whatChanged')}</h6>${changed}<h6>${t('mutation.whereChanged')}</h6>${location ? `<ul class="mutation-location">${location}</ul>` : `<p class="meta">${t('mutation.noLocation')}</p>`}${source}<h6>${t('mutation.whatHappened')}</h6><p>${evidence}</p></article>`;
  };
  const mutationBody = ac => {
    if (!data.mutationSummary) return '';
    const safeguard = safeguardFor(ac, 'MUTATION_TESTING');
    const assessment = mutationFor(ac);
    if (safeguard.verdict === 'DISABLED' || safeguard.verdict === 'INCOMPLETE') return '';
    if (!assessment || assessment.attributionGap) return `<p>${t('mutation.noAttributed')}</p>`;
    const undetected = ac.undetectedMutations || [];
    const missSummary = (ac.mutationMissCounts || []).map(item => {
      const label = item.classification === 'KILLED_BY_OTHER_AC' ? t('mutation.countCrossAc')
        : item.classification === 'SURVIVED' ? t('mutation.countSurvived')
        : item.classification === 'TIMED_OUT' ? t('mutation.countTimedOut')
        : item.classification === 'KILLED_WITHOUT_MATCHED_AC' ? t('mutation.countKilledUnknown')
        : t('mutation.countOther');
      return item.classification === 'OTHER_STATUS'
        ? `${label} ${e(item.pitStatus)}: ${e(item.count)}`
        : `${label}: ${e(item.count)}`;
    }).join(' · ');
    return `<p>${t('mutation.summary', e(assessment.coveredMutantCount), informationControl('attributedChanges'), e(assessment.killedByAcceptanceMethodMutantCount), e(undetected.length))}</p>${missSummary ? `<p class="meta">${missSummary}</p>` : ''}${undetected.map(mutationDetail).join('')}`;
  };
  const safeguardOverviewItem = (ac, item) => {
    const label = t(`acResults.${item.name === 'PUBLIC_ACCEPTANCE' ? 'publicAcceptance' : item.name === 'HIDDEN_TESTS' ? 'hiddenTests' : item.name === 'EXPECTED_RESULT_CHECK' ? 'expectedResult' : item.name === 'PROPERTY_BASED_TESTING' ? 'propertyTesting' : 'mutationTesting'}`);
    const outcome = safeguardLabel(item);
    const reason = safeguardReason(item);
    const needsAttention = item.verdict === 'FAIL' || item.verdict === 'INCOMPLETE';
    const attentionClass = needsAttention ? ' requires-attention' : '';
    const reasonMarkup = needsAttention ? `<span class="safeguard-chip-reason">${e(reason)}</span>` : '';
    return `<a class="safeguard-chip ${e(item.verdict)} outcome-${e(item.outcome)}${attentionClass}" href="#ac-${id(ac.acId)}-${id(item.name.toLowerCase())}" aria-label="${e(`${label}: ${outcome}. ${reason}`)}"><span class="safeguard-chip-label">${e(label)}</span><strong>${e(outcome)}</strong>${reasonMarkup}</a>`;
  };
  const acCard = ac => {
    const statusText = ac.status === 'FAIL' ? t('verification.failedAc') : ac.status === 'NOT_REPORTED' ? t('verification.incompleteAc') : t('verification.passedAc');
    const overview = (ac.safeguards || []).map(item => safeguardOverviewItem(ac, item)).join('');
    const acStatusLabel = ac.status === 'NOT_REPORTED' ? t('acResults.incomplete') : ac.status === 'FAIL' ? t('acResults.failed') : t('acResults.passed');
    const identityId = `ac-identity-${id(ac.acId)}`;
    const readerId = `ac-reader-${id(ac.acId)}`;
    const readerLabel = t('verification.readerDetails', `${ac.acId}: ${ac.title}`);
    const readerDetails = `<div class="ac-reader" id="${readerId}" role="region" aria-labelledby="${identityId}" aria-label="${e(readerLabel)}" hidden><div class="ac-card-body">${safeguardCard(ac, 'PUBLIC_ACCEPTANCE', t('acResults.publicAcceptance'), `<h5>${t('acResults.publicCases')}</h5>${casesMarkup(ac, 'PUBLIC')}`)}${queryFilesDisclosure(ac, 'verification')}${safeguardCard(ac, 'HIDDEN_TESTS', t('acResults.hiddenTests'), `<h5>${t('acResults.hiddenCases')}</h5>${casesMarkup(ac, 'HIDDEN')}`)}${safeguardCard(ac, 'EXPECTED_RESULT_CHECK', t('acResults.expectedResult'))}${safeguardCard(ac, 'PROPERTY_BASED_TESTING', t('acResults.propertyTesting'), propertyResultsFor(ac))}${safeguardCard(ac, 'MUTATION_TESTING', t('acResults.mutationTesting'), `<p class="mutation-intro">${t('mutation.intro')}</p>${mutationBody(ac)}`)}<details class="ac-technical" id="ac-technical-${id(ac.acId)}"><summary>${t('technical.heading')}</summary><p class="meta">${t('technical.description')}</p>${(ac.safeguards || []).map(item => `<p><code>${e(item.technicalGate)}</code>: ${e(item.explanation)}</p>`).join('')}</details></div></div>`;
    const operationBacked = (ac.scenarioSteps || []).some(step => (step.operations || []).length > 0);
    return `<article class="ac-card ${e(ac.status)}" id="verification-${id(ac.acId)}" data-ac-id="${e(ac.acId)}" data-operation-backed="${operationBacked}" data-expanded="false"><div class="ac-identity-row" data-ac-identity><div class="ac-identity" id="${identityId}"><span class="ac-id">${e(ac.acId)}</span><h3>${e(ac.title)}</h3>${statusBadge(ac.status, acStatusLabel)}</div><button class="ac-reading-control" type="button" data-ac-toggle="${e(ac.acId)}" aria-controls="${readerId}" aria-expanded="false" aria-label="${e(t('verification.expandThis'))} ${e(ac.acId)}">${t('verification.expandThis')}</button></div><div class="ac-key-result"><p class="ac-result ${e(ac.status)}"><strong>${t('verification.acResult')}:</strong> ${e(statusText)}</p><nav class="safeguard-overview" aria-label="${e(t('verification.acResult'))}">${overview}</nav></div>${readerDetails}</article>`;
  };
  const firstRecordedFailure = ac => {
    const valueAtPointer = (evidence, key) => {
      const pointer = exactJsonPointers.get(evidence) || '';
      const valuePointer = pointer ? `${pointer}/value` : '';
      return e(jsonValue(evidence.value[key], childJsonPointer(valuePointer, key)));
    };
    const matchingSingleProperty = (actual, expected) => {
      if (actual?.present !== true || expected?.present !== true) return null;
      const actualValue = actual.value;
      const expectedValue = expected.value;
      if (!actualValue || !expectedValue || Array.isArray(actualValue) || Array.isArray(expectedValue)
          || typeof actualValue !== 'object' || typeof expectedValue !== 'object') return null;
      const actualKeys = Object.keys(actualValue);
      const expectedKeys = Object.keys(expectedValue);
      if (actualKeys.length !== 1 || expectedKeys.length !== 1 || actualKeys[0] !== expectedKeys[0]) return null;
      return { key: actualKeys[0], actual: valueAtPointer(actual, actualKeys[0]), expected: valueAtPointer(expected, actualKeys[0]) };
    };
    for (const [caseIndex, item] of (ac.cases || []).entries()) {
      const caseKey = `${id(ac.acId)}-${caseIndex + 1}-${id(item.caseId)}`;
      const steps = ac.scenarioSteps || [];
      const operations = new Map();
      let number = 0;
      steps.forEach((step, stepIndex) => (step.operations || []).forEach(operation => {
        number += 1;
        operations.set(operation.id, {
          operation,
          number,
          anchor: `verify-case-${caseKey}-step-${stepIndex + 1}-operation-${number}`
        });
      }));
      const operationLabel = operationId => {
        const entry = operations.get(operationId);
        if (!entry) return `<code>${e(operationId || '')}</code>`;
        const uri = entry.operation.uriFrom
          ? t('bdd.location', e(operations.get(entry.operation.uriFrom)?.number || ''))
          : summaryUri(entry.operation.uri);
        const route = [entry.operation.method, uri].filter(Boolean).join(' ');
        return `${t('bdd.operationNumber', e(entry.number))}${route ? ` <code>${e(route)}</code>` : ''}`;
      };
      const operationLink = operationId => {
        const entry = operations.get(operationId);
        const label = operationLabel(operationId);
        return entry ? `<a href="#${e(entry.anchor)}" data-operation-id="${e(operationId)}">${label}</a>` : label;
      };
      const operationReference = operationId => {
        const entry = operations.get(operationId);
        return entry
          ? `<a href="#${e(entry.anchor)}" data-operation-id="${e(operationId)}">${t('bdd.operationNumber', e(entry.number))}</a>`
          : operationLink(operationId);
      };
      const fieldLabel = field => fieldMarkup(field);
      const caseLabel = t('bdd.failureCase', String(caseIndex + 1).padStart(2, '0'), e(item.caseId));
      const inputReference = (operationId, inputName) => {
        const entry = operations.get(operationId);
        const bindings = entry?.operation.inputs || [];
        const index = bindings.findIndex(binding => binding.name === inputName);
        const binding = index >= 0 ? bindings[index] : null;
        const location = binding?.in ? t(`bdd.inputLocation.${binding.in}`) : '';
        const label = `${operationLabel(operationId)}${location ? ` · <span class="bdd-detail-label">${e(location)}</span>` : ''} · <code>${e(inputName || '')}</code>`;
        return entry && index >= 0
          ? `<a href="#${e(`${entry.anchor}-input-${index + 1}`)}" data-operation-id="${e(operationId)}">${label}</a>`
          : label;
      };
      for (const [stepIndex, step] of steps.entries()) {
        const runtime = item.steps?.[stepIndex];
        if (!step.stepId || runtime?.stepId !== step.stepId) continue;
        const results = runtime.operationResults || [];
        for (const result of results) {
          if (result.status === 'PASSED') continue;
          const sourceAnchor = `bdd-source-${caseKey}-step-${stepIndex + 1}`;
          const hasSource = step.sourceRef || ac.stepMethodSources?.[step.stepId];
          const sourceLink = hasSource ? `<a class="problem-source-link" href="#${e(sourceAnchor)}">${t('bdd.source')}</a>` : '';
          const recordedAt = `<p class="problem-links"><span>${t('bdd.failureStep', e(stepIndex + 1))}</span>${sourceLink}</p>`;
          if (result.kind === 'CHECK' && Number.isInteger(result.checkIndex) && result.checkIndex >= 0) {
            const check = step.checks?.[result.checkIndex];
            if (!check || check.operation !== result.operationId) continue;
            const checkAnchor = `verify-case-${caseKey}-step-${stepIndex + 1}-check-${result.checkIndex + 1}`;
            const ruleReference = check.otherInput
              ? inputReference(check.otherOperation || check.operation, check.otherInput)
              : check.otherOperation
                ? `${operationReference(check.otherOperation)} ${fieldLabel(check.otherField || '')}`
                : '';
            const reference = check.otherInput
              ? inputReference(check.otherOperation || check.operation, check.otherInput)
              : check.otherOperation
                ? `${operationLink(check.otherOperation)} ${fieldLabel(check.otherField || '')}`
                : '';
            const patternCheck = ['MATCHES', 'FIND', 'LOOKING_AT'].includes(check.operator);
            const hasPattern = result.right?.present === true;
            const pattern = hasPattern && typeof result.right.value === 'string'
              ? `<code>${e(result.right.value)}</code>`
              : hasPattern ? evidenceText(result.right) : `<span class="bdd-missing">${t('bdd.noValue')}</span>`;
            const patternInput = check.patternInput ? ` <small>${t('bdd.patternSource')} <code>${e(check.patternInput)}</code></small>` : '';
            const patternScope = check.operator === 'MATCHES' ? t('bdd.exactScope') : check.operator === 'FIND' ? t('bdd.searchScope') : t('bdd.prefixScope');
            const patternReference = patternCheck
              ? `${patternScope}${patternInput} ${pattern} <small>${t('bdd.regexFlags')} <code>${patternFlags(check.flags).map(e).join(', ') || e(t('bdd.noExternalFlags'))}</code></small>`
              : '';
            const hasRightOperand = result.right?.present === true;
            const rightOperand = patternCheck
              ? `<p class="problem-operand"><span>${t('bdd.failurePattern')}</span><span>${patternReference}</span></p>`
              : reference
                ? `<p class="problem-operand"><span>${t('bdd.failureReference')}</span><span>${reference} ${hasRightOperand ? evidenceText(result.right) : `<span class="bdd-missing">${t('bdd.noValue')}</span>`}</span></p>`
                : '';
            const outcome = result.status === 'INVALID' ? t('bdd.failureCouldNotEvaluate') : t('bdd.failedComparison');
            const diagnostic = result.status === 'INVALID' ? diagnosticMarkup(result) : '';
            const requirement = `${operationReference(check.operation)} ${fieldLabel(check.field || '')} ${e(checkMeaning(check))}${ruleReference ? ` ${ruleReference}` : ''}`;
            const actualOperand = `${operationLink(check.operation)} ${fieldLabel(check.field || '')} ${evidenceText(result.left)}`;
            return `<div class="problem-detail" data-nav-case="${e(item.caseId)}" data-result-kind="CHECK" data-result-status="${e(result.status)}" data-operation-id="${e(check.operation)}" data-check-index="${e(result.checkIndex)}"><p><a class="problem-target" href="#${e(checkAnchor)}">${caseLabel} · ${t('bdd.checkNumber', e(result.checkIndex + 1))}</a></p><p class="problem-rule"><span>${t('bdd.failureRule')}</span> ${requirement}</p><p class="problem-operand"><span>${t('bdd.failureActual')}</span><span>${actualOperand}</span></p>${rightOperand}<p class="problem-outcome">${e(outcome)} ${diagnostic}</p>${recordedAt}</div>`;
          }
          if (result.kind === 'EXPECTED' && result.checkIndex === -1) {
            const entry = operations.get(result.operationId);
            if (!entry || !(entry.operation.expected || []).includes(result.expectedKey)) continue;
            const anchor = `verify-case-${caseKey}-step-${stepIndex + 1}-expected-${results.filter(row => row.kind === 'EXPECTED' && row.checkIndex === -1).indexOf(result) + 1}`;
            const fieldDifferences = recordedFieldDifferences(runtime, result);
            const fieldDifference = fieldDifferences === undefined ? undefined
              : Array.isArray(fieldDifferences) && fieldDifferences.length === 1 ? fieldDifferences[0] : null;
            const single = fieldDifference === undefined
              ? matchingSingleProperty(result.left, result.right) : null;
            const groupPath = single ? `${result.expectedKey} /${pointerSegment(single.key)}` : result.expectedKey;
            const fieldPath = single ? `/${pointerSegment(single.key)}` : '';
            const fields = fieldDifference
              ? `<div class="problem-value-pair"><p><span>${t('bdd.failureExpected')}</span><code>${e(fieldDifference.expected)}</code></p><p><span>${t('bdd.failureActual')}</span><code>${e(fieldDifference.actual)}</code></p></div>`
              : single
              ? `<div class="problem-value-pair"><p><span>${t('bdd.failureExpected')}</span><code>${single.expected}</code></p><p><span>${t('bdd.failureActual')}</span><code>${single.actual}</code></p></div>`
              : `<div class="problem-value-pair"><p><span>${t('bdd.failureExpected')}</span>${evidenceText(result.right)}</p><p><span>${t('bdd.failureActual')}</span>${evidenceText(result.left)}</p></div>`;
            const outcome = result.status === 'INVALID' ? t('bdd.failureCouldNotEvaluate') : t('bdd.failureMismatch');
            const diagnostic = result.status === 'INVALID' ? diagnosticMarkup(result) : '';
            const field = fieldDifference ? fieldMarkup(fieldDifference.pointer)
              : single ? fieldMarkup(fieldPath) : `<code title="${e(groupPath)}">${e(groupPath)}</code>`;
            return `<div class="problem-detail" data-nav-case="${e(item.caseId)}" data-result-kind="EXPECTED" data-result-status="${e(result.status)}" data-operation-id="${e(result.operationId)}" data-expected-key="${e(result.expectedKey)}"><p><a class="problem-target" href="#${e(anchor)}">${caseLabel} · ${t('bdd.expectedCheck')}</a></p><p class="problem-location" title="${e(groupPath)}">${operationLink(result.operationId)} · ${field}</p>${fields}<p class="problem-outcome">${e(outcome)} ${diagnostic}</p>${recordedAt}</div>`;
          }
        }
      }
    }
    return '';
  };
  const needsAttention = acs => {
    const items = acs.filter(ac => ac.status !== 'PASS');
    const fallback = data.verdict === 'PASS'
      ? 'problems.none'
      : data.verdict === 'FAIL' ? 'problems.failedWithoutDetails' : 'problems.noEvidence';
    return `<section class="problem-summary" id="problems"><h2>${t('problems.heading')}</h2>${items.length ? `<ol>${items.map(ac => `<li><a class="problem-summary-ac-link" href="#verification-${id(ac.acId)}">${e(ac.acId)}: ${e(ac.title)}</a><span class="problem-summary-status">${e(ac.status === 'FAIL' ? t('verification.failedAc') : t('verification.incompleteAc'))}</span>${(ac.safeguards || []).filter(item => item.verdict === 'INCOMPLETE').map(item => { const caseIds = item.reason === 'NARRATIVE_RECORD_MISSING' ? (ac.cases || []).filter(testCase => testCase.visibility === 'PUBLIC' && testCase.status === 'PASS' && testCase.narrativeRecorded === false).map(testCase => testCase.caseId) : []; const label = item.name === 'PUBLIC_ACCEPTANCE' ? t('acResults.publicAcceptance') : item.name === 'HIDDEN_TESTS' ? t('acResults.hiddenTests') : item.name === 'EXPECTED_RESULT_CHECK' ? t('acResults.expectedResult') : item.name === 'PROPERTY_BASED_TESTING' ? t('acResults.propertyTesting') : t('acResults.mutationTesting'); return `<p>${e(label)}: ${e(safeguardReason(item))}</p>${caseIds.length ? `<p>${t('verification.missingOperationSteps', e(caseIds.join(', ')))}</p>` : ''}`; }).join('')}${firstRecordedFailure(ac)}</li>`).join('')}</ol>` : `<p>${t(fallback)}</p>`}</section>`;
  };
  const technicalMutationEvidence = (value, gateValue) => {
    if (!value) return `<details id="mutation-technical-details"><summary>${t('mutation.technicalDetails')}</summary>${gateCard(gateValue)}</details>`;
    const outcome = rows => !rows?.length ? '' : `<div class="table-wrap"><table><thead><tr><th>${t('mutation.pitStatus')}</th><th>${t('mutation.detected')}</th><th>${t('mutation.mutants')}</th></tr></thead><tbody>${rows.map(row => `<tr><td><code>${e(row.status)}</code></td><td>${e(row.detected)}</td><td>${e(row.count)}</td></tr>`).join('')}</tbody></table></div>`;
    const detected = (value.mutations || []).filter(item => item.detected).length;
    return `<details id="mutation-technical-details"><summary>${t('mutation.technicalDetails')}</summary>${gateCard(gateValue)}<p>${t('mutation.profile', `<code>${e(value.pitVersion)}</code>`, `<code>${e(value.managedProfileId)}</code>`)}</p><h3>${t('mutation.global')}</h3><p>${t('mutation.detectedCount', e(detected), e(value.producerMutationCount))}</p><p class="meta">${t('mutation.globalMeaning')}</p><p>${t('mutation.producerCounts', e(value.producerMutationCount), e(value.uniquelyAttributedMutationCount), e(value.unattributedMutationCount))}</p><h3>${t('mutation.operatorIds')}</h3><ul>${(value.managedOperatorIds || []).map(operator => `<li><code>${e(operator)}</code></li>`).join('')}</ul><h3>${t('mutation.rawOutcomes')}</h3>${outcome(value.producerOutcomeCounts)}<h3>${t('mutation.perAc')}</h3><p class="meta">${t('mutation.perAcMeaning')}</p><div class="table-wrap"><table><thead><tr><th>${t('mutation.ac')}</th><th>${t('mutation.covered')}</th><th>${t('mutation.detectedByMethod')}</th></tr></thead><tbody>${(value.assessments || []).map(assessment => `<tr><td>${e(assessment.acId)}</td><td>${e(assessment.coveredMutantCount)}</td><td>${e(assessment.killedByAcceptanceMethodMutantCount)}</td></tr>`).join('')}</tbody></table></div><h3>${t('mutation.rawFindings')}</h3>${(value.mutations || []).map((item, index) => `<article class="case-card"><h4>${t('mutation.record', index + 1, e(item.status))}</h4><p>${e(item.description)}</p><p class="meta">${t('mutation.mutator', `<code>${e(item.mutator)}</code>`, e(item.detected))}</p><h5>${t('mutation.coveringTests')}</h5><ul>${(item.coveringTests || []).map(selector => `<li><code>${e(selector)}</code></li>`).join('')}</ul><h5>${t('mutation.killingTests')}</h5><ul>${(item.killingTests || []).map(selector => `<li><code>${e(selector)}</code></li>`).join('')}</ul><h5>${t('mutation.succeedingTests')}</h5><ul>${(item.succeedingTests || []).map(selector => `<li><code>${e(selector)}</code></li>`).join('')}</ul></article>`).join('')}</details>`;
  };
  const technicalEvidence = () => `<details class="report-section technical-evidence" id="technical-evidence"><summary><h2>${t('technical.heading')}</h2></summary><p>${t('technical.description')}</p><section id="contract-integrity"><h3>${t('verification.contractIntegrity')}</h3>${gateCard(gate('CONTRACT_INTEGRITY'))}</section><section id="public-acceptance"><h3>${t('verification.publicAcceptance')}</h3>${gateCard(gate('JUNIT'))}${gateCard(gate('EXPECTED_CONSUMPTION'))}</section><section id="hidden-tests"><h3>${t('verification.hiddenTests')}</h3>${gateCard(gate('REVIEWER_JUNIT'))}</section><section id="property-testing"><h3>${t('verification.propertyTesting')}</h3>${gateCard(gate('PROPERTY'))}</section><section id="mutation-testing"><h3>${t('verification.mutationTesting')}</h3>${technicalMutationEvidence(data.mutationAttribution, gate('MUTATION'))}</section></details>`;
  const mutationTechnicalCoordinates = () => {
    const details = document.querySelector('#mutation-technical-details');
    const value = data.mutationAttribution;
    if (!details || !value) return;
    const rows = (value.mutations || []).map((item, index) => {
      const location = [
        item.sourceFile ? t('mutation.sourceFile', `<code>${e(item.sourceFile)}</code>`) : '',
        item.mutatedClass ? t('mutation.productionClass', `<code>${e(item.mutatedClass)}</code>`) : '',
        item.mutatedMethod ? t('mutation.method', `<code>${e(item.mutatedMethod)}</code>`) : '',
        item.methodDescription ? t('mutation.descriptor', `<code>${e(item.methodDescription)}</code>`) : '',
        item.lineNumber != null ? t('mutation.line', `<code>${e(item.lineNumber)}</code>`) : '',
        item.block != null ? t('mutation.block', `<code>${e(item.block)}</code>`) : '',
        item.index != null ? t('mutation.bytecodeIndex', `<code>${e(item.index)}</code>`) : ''
      ].filter(Boolean).map(item => `<li>${item}</li>`).join('');
      const source = item.originalSourceLine ? code('java', item.originalSourceLine) : `<p class="meta">${t('mutation.noLocation')}</p>`;
      const attributed = (item.attributedAcceptanceConditionIds || []).map(ac => `<li><code>${e(ac)}</code></li>`).join('') || `<li>${t('common.none')}</li>`;
      const detected = (item.detectedAcceptanceConditionIds || []).map(ac => `<li><code>${e(ac)}</code></li>`).join('') || `<li>${t('common.none')}</li>`;
      return `<article class="case-card"><h4>${t('mutation.mutant', index + 1)}</h4>${location ? `<ul class="mutation-location">${location}</ul>` : ''}${source}<h5>${t('mutation.attributedAc')}</h5><ul>${attributed}</ul><h5>${t('mutation.detectedAc')}</h5><ul>${detected}</ul></article>`;
    }).join('');
    const section = document.createElement('section');
    section.innerHTML = `<h3>${t('mutation.rawCoordinates')}</h3>${rows}`;
    details.append(section);
  };
  const verificationPage = () => {
    document.title = t('verification.title'); document.getElementById('title').textContent = t('verification.title');
    const conclusion = data.verdict === 'PASS' ? t('verification.pass') : data.verdict === 'FAIL' ? t('verification.fail') : t('verification.incomplete');
    document.getElementById('notice').textContent = conclusion;
    const run = data.run || {}; const scope = data.deliveryScope || {}; const selectedIds = scope.acceptanceConditionIds || []; const selected = selectedIds.join(', '); const fullContract = !scope.testClass && !selectedIds.length; const scopeSource = scope.testClass ? t('verification.scopeFromClass', scope.testClass) : fullContract ? t('verification.fullContract') : t('verification.scopeFromAc'); const scopeSummary = fullContract ? t('verification.scopeCounts', e(scopeSource), e(scope.executedHiddenRows ?? 0), e(scope.executedPublicProperties ?? 0)) : t('verification.scope', e(scopeSource), e(selected), e(scope.executedHiddenRows ?? 0), e(scope.executedPublicProperties ?? 0)); const scopedPassExplanation = data.verdict === 'PASS' && selectedIds.length ? `<p class="meta scoped-pass">${e(t('verification.scopedPass'))}</p>` : '';
    const acs = data.acceptanceConditions || [];
    const passed = run.passedAcceptanceConditionCount ?? acs.filter(ac => ac.status === 'PASS').length;
    const failed = run.failedAcceptanceConditionCount ?? acs.filter(ac => ac.status === 'FAIL').length;
    const incomplete = run.incompleteAcceptanceConditionCount ?? acs.filter(ac => ac.status === 'NOT_REPORTED').length;
    const integrityVerdict = gate('CONTRACT_INTEGRITY').verdict;
    const publicTotal = run.selectedPublicCaseCount ?? 0;
    const publicPassed = run.passedPublicCaseCount ?? 0;
    let publicSummary = '';
    if (publicTotal === 1 && publicPassed === 1) {
      publicSummary = `<p class="run-evidence">${t('verification.onePublicCasePassed')}</p>`;
    } else if (publicTotal > 0 && publicPassed === publicTotal) {
      publicSummary = `<p class="run-evidence">${t('verification.allPublicCasesPassed', e(publicPassed))}</p>`;
    } else if (publicTotal > 0) {
      publicSummary = `<p class="run-evidence">${t('verification.publicCasesPassed', e(publicPassed), e(publicTotal))}</p>`;
    }
    const publicFailureSummary = run.publicFailureWithoutFailedCase
      ? `<p class="run-evidence">${t('verification.unattributedPublicFailure')}</p>` : '';
    const observation = data.mutationObservation;
    const mutationObservationSummary = mutationObservationText(observation);
    const acLabel = acs.length === 1 ? 'AC' : 'ACs';
    const problemCount = t(failed === 1 ? 'verification.aggregateProblemOne' : 'verification.aggregateProblemMany', e(failed));
    const mutationSummary = mutationObservationSummary
      ? `<p class="run-evidence mutation-observation">${e(mutationObservationSummary)}</p>` : '';
    const mutationReaderSummary = mutationCounts(data.mutationSummary);
    document.getElementById('summary').innerHTML = `<section class="report-intro verification ${e(data.verdict)}"><h2>${e(conclusion)}</h2><p>${t('verification.aggregate', e(acs.length), e(acLabel), e(passed), e(problemCount), e(incomplete))}</p>${publicSummary}${publicFailureSummary}${mutationSummary}${mutationReaderSummary}<section class="contract-integrity-summary ${e(integrityVerdict)}" data-integrity-verdict="${e(integrityVerdict)}" aria-label="${e(t('verification.contractIntegrity'))}"><span>${e(t('verification.contractIntegrity'))}</span><strong>${e(contractIntegritySummary())}</strong></section><p class="meta">${t('verification.run', `<code>${e(run.runId || t('verification.unavailable'))}</code>`, e(run.startedAt || t('verification.unavailable')), e(run.finishedAt || data.generatedAt || t('verification.unavailable')))}</p><p class="meta">${scopeSummary}</p>${scopedPassExplanation}</section><section class="filter-controls" aria-label="${t('verification.filters')}"><label>${t('verification.find')} <input id="case-query" type="search" autocomplete="off"></label>${['FAIL','PASS','NOT_REPORTED'].map(status => `<button type="button" data-status-filter="${status}" aria-pressed="false">${status}</button>`).join('')}</section>${needsAttention(acs)}`;
    const blocked = `<p class="suppressed">${contractIntegritySummary()}</p>`;
    const readingToolbar = `<div class="ac-reading-toolbar" data-ac-toolbar role="toolbar" aria-label="${e(t('verification.readingToolbar'))}" aria-controls="ac-list" aria-busy="false"><button type="button" class="global-reading-control" data-global-reading aria-expanded="false">${t('verification.expandAll')}</button><span class="bulk-reading-status" data-bulk-status data-completed="0" data-total="0" role="status" aria-live="polite"></span></div>`;
    document.getElementById('report').innerHTML = `<section class="report-section verification-workspace" id="all-acs"><h2>${t('verification.allAcs')}</h2>${integrityFailed() ? blocked : `${readingToolbar}<div id="ac-list" class="ac-list">${acs.map(acCard).join('')}</div>`}</section>${technicalEvidence()}`;
    document.getElementById('outline').innerHTML = `<h2>${t('verification.outline')}</h2><a href="#problems">${t('verification.needsAttention')}</a><a href="#all-acs">${t('verification.allAcs')}</a><a href="#technical-evidence">${t('technical.heading')}</a>`;
  };
  const acCards = () => [...document.querySelectorAll('#ac-list > .ac-card')];
  const cardForAcId = acId => acCards().find(card => card.dataset.acId === acId);
  let activeAcId = null;
  let bulkOperation = null;
  let fragmentScrollToken = 0;
  const setActiveAc = card => {
    if (card?.dataset.acId) {
      activeAcId = card.dataset.acId;
      updateStickyOffset();
    }
  };
  const activeAcCard = () => cardForAcId(activeAcId) || acCards()[0] || null;
  const captureAnchor = card => card ? { card, top: card.getBoundingClientRect().top } : null;
  const restoreAnchor = anchor => {
    if (!anchor?.card || typeof window.scrollBy !== 'function') return;
    const delta = anchor.card.getBoundingClientRect().top - anchor.top;
    if (Math.abs(delta) > 0.5) window.scrollBy(0, delta);
  };
  const focusWithoutScroll = element => {
    if (!element || typeof element.focus !== 'function') return;
    try { element.focus({ preventScroll: true }); } catch (_error) { element.focus(); }
  };
  const materializeCase = details => {
    if (!details || details.dataset.loaded === 'true') return;
    const record = lazyCases.get(details.dataset.lazyCase);
    if (!record) return;
    details.querySelector('.lazy-case-content').innerHTML = verificationCaseContent(record.ac, record.item, record.caseIndex);
    details.dataset.loaded = 'true';
  };
  const setCaseExpanded = (details, expanded) => {
    if (expanded) materializeCase(details);
    details.open = expanded;
  };
  const setAcExpanded = (card, expanded) => {
    if (!card) return;
    const reader = card.querySelector('.ac-reader');
    const control = card.querySelector('[data-ac-toggle]');
    if (!reader || !control) return;
    reader.hidden = !expanded;
    card.dataset.expanded = String(expanded);
    control.setAttribute('aria-expanded', String(expanded));
    const label = expanded ? t('verification.collapseThis') : t('verification.expandThis');
    control.textContent = label;
    control.setAttribute('aria-label', `${label} ${card.dataset.acId}`);
    reader.querySelectorAll('details[data-lazy-case]').forEach(details => setCaseExpanded(details, expanded));
  };
  const globalReadingControl = () => document.querySelector('[data-global-reading]');
  const setGlobalState = (state, status = '', completed = 0) => {
    const toolbar = document.querySelector('[data-ac-toolbar]');
    const control = globalReadingControl();
    const live = document.querySelector('[data-bulk-status]');
    const total = acCards().length;
    if (!toolbar || !control || !live) return;
    toolbar.setAttribute('aria-busy', String(state === 'busy'));
    control.disabled = total === 0;
    control.dataset.readingState = state;
    live.dataset.completed = String(completed);
    live.dataset.total = String(total);
    control.setAttribute('aria-expanded', String(state === 'expanded'));
    control.textContent = state === 'busy'
      ? t('verification.stopBulk')
      : state === 'expanded' ? t('verification.collapseAll') : t('verification.expandAll');
    live.textContent = status;
  };
  const refreshGlobalReadingState = () => {
    const cards = acCards();
    const expanded = cards.filter(card => card.dataset.expanded === 'true').length;
    const state = expanded === 0 ? 'key' : expanded === cards.length ? 'expanded' : 'mixed';
    const status = state === 'expanded'
      ? t('verification.expandedAll')
      : state === 'mixed'
        ? t('verification.someExpanded')
        : t('verification.keyResultsOnly');
    setGlobalState(state, status, expanded);
  };
  const collapseAllAcReaders = (status = t('verification.keyResultsOnly'), completed = 0) => {
    const anchor = captureAnchor(activeAcCard());
    acCards().forEach(card => setAcExpanded(card, false));
    setGlobalState('key', status, completed);
    restoreAnchor(anchor);
    focusWithoutScroll(globalReadingControl());
  };
  const scheduleBulkBatch = (token, callback) => {
    token.timer = window.setTimeout(callback, 16);
  };
  const stopBulkExpansion = () => {
    if (!bulkOperation) return false;
    const token = bulkOperation;
    token.cancelled = true;
    if (token.timer != null) window.clearTimeout(token.timer);
    bulkOperation = null;
    collapseAllAcReaders(t('verification.expansionInterrupted', token.completed, token.total), token.completed);
    return true;
  };
  const expandAllAcReaders = () => {
    if (bulkOperation) return stopBulkExpansion();
    const cards = acCards();
    if (!cards.length) return false;
    const anchor = captureAnchor(activeAcCard());
    const token = { cancelled: false, completed: 0, total: cards.length, timer: null, anchor, anchorIndex: anchor ? cards.indexOf(anchor.card) : -1 };
    bulkOperation = token;
    cards.forEach(card => setAcExpanded(card, false));
    if (token.anchorIndex > 0) restoreAnchor(token.anchor);
    setGlobalState('busy', t('verification.expanding', 0, token.total), 0);
    const batchSize = 4;
    const runBatch = () => {
      if (bulkOperation !== token || token.cancelled) return;
      try {
        const end = Math.min(token.completed + batchSize, token.total);
        for (; token.completed < end; token.completed += 1) setAcExpanded(cards[token.completed], true);
        if (token.anchorIndex > 0) restoreAnchor(token.anchor);
        if (token.completed >= token.total) {
          bulkOperation = null;
          setGlobalState('expanded', t('verification.expandedAll'), token.total);
          if (token.anchorIndex > 0) restoreAnchor(token.anchor);
          focusWithoutScroll(globalReadingControl());
          return;
        }
        setGlobalState('busy', t('verification.expanding', token.completed, token.total), token.completed);
        scheduleBulkBatch(token, runBatch);
      } catch (_error) {
        bulkOperation = null;
        setGlobalState('key', t('verification.expansionInterrupted', token.completed, token.total), token.completed);
        if (token.anchorIndex > 0) restoreAnchor(token.anchor);
        focusWithoutScroll(globalReadingControl());
      }
    };
    scheduleBulkBatch(token, runBatch);
    return true;
  };
  const revealDisclosurePath = target => {
    let disclosure = target?.closest?.('details') || null;
    while (disclosure) {
      if (disclosure.dataset.lazyCase) materializeCase(disclosure);
      disclosure.open = true;
      disclosure = disclosure.parentElement?.closest?.('details') || null;
    }
  };
  const resolveHashTarget = hash => {
    const raw = String(hash || '').replace(/^#/, '');
    if (!raw) return null;
    let target = document.getElementById(raw);
    if (target) return target;
    try { target = document.getElementById(decodeURIComponent(raw)); } catch (_error) { target = null; }
    if (target) return target;
    const caseAnchor = lazyCaseAnchors.get(raw);
    if (caseAnchor) {
      const details = document.getElementById(caseAnchor);
      if (details) materializeCase(details);
      target = document.getElementById(raw);
      if (target) return target;
    }
    return null;
  };
  const stickyTargetGap = () => {
    const value = typeof window.getComputedStyle === 'function'
      ? window.getComputedStyle(document.documentElement).getPropertyValue('--ac-reading-target-gap')
      : '';
    const match = String(value).trim().match(/^([0-9.]+)(px|rem|em)$/);
    if (!match) return 0;
    const amount = Number.parseFloat(match[1]);
    if (!Number.isFinite(amount)) return 0;
    if (match[2] === 'px') return amount;
    const rootFontSize = Number.parseFloat(window.getComputedStyle(document.documentElement).fontSize);
    return Number.isFinite(rootFontSize) ? amount * rootFontSize : 0;
  };
  const scrollTargetIntoView = target => {
    if (!target || typeof target.scrollIntoView !== 'function') return;
    const token = ++fragmentScrollToken;
    let frameCount = 0;
    let stableFrames = 0;
    let previousStickyBottom = null;
    const schedule = callback => {
      if (typeof window.requestAnimationFrame === 'function') window.requestAnimationFrame(callback);
      else window.setTimeout(callback, 0);
    };
    const align = initial => {
      if (token !== fragmentScrollToken) return;
      updateStickyOffset();
      const runInstantScroll = callback => {
        const previousBehavior = document.documentElement.style.scrollBehavior;
        document.documentElement.style.scrollBehavior = 'auto';
        try { callback(); } finally { document.documentElement.style.scrollBehavior = previousBehavior; }
      };
      if (initial) runInstantScroll(() => target.scrollIntoView({ behavior: 'auto', block: 'start', inline: 'nearest' }));
      const toolbarBottom = document.querySelector('[data-ac-toolbar]')?.getBoundingClientRect().bottom || 0;
      const identity = target.closest?.('.ac-card')?.querySelector('[data-ac-identity]');
      const identityBottom = identity && !target.contains(identity) ? identity.getBoundingClientRect().bottom : 0;
      const stickyBottom = Math.max(0, toolbarBottom, identityBottom);
      const desiredTop = stickyBottom + stickyTargetGap();
      const targetTop = target.getBoundingClientRect().top;
      const delta = targetTop - desiredTop;
      if (Math.abs(delta) > 0.5) {
        runInstantScroll(() => {
          if (typeof window.scrollBy === 'function') window.scrollBy(0, delta);
          else if (typeof window.scrollTo === 'function') window.scrollTo(window.scrollX, window.scrollY + delta);
        });
      }
      stableFrames = previousStickyBottom != null && Math.abs(stickyBottom - previousStickyBottom) < 0.5
        ? stableFrames + 1 : 0;
      previousStickyBottom = stickyBottom;
      frameCount += 1;
      if (frameCount < 16 && (stableFrames < 3 || targetTop < desiredTop - 0.5)) schedule(() => align(false));
    };
    schedule(() => align(true));
  };
  const revealHash = (hash, scroll = true) => {
    const target = resolveHashTarget(hash);
    if (!target) return false;
    const card = target.closest?.('.ac-card');
    if (card) {
      setActiveAc(card);
      if (card.dataset.expanded !== 'true') setAcExpanded(card, true);
    }
    revealDisclosurePath(target);
    const caseValues = review && target.matches('.case-card') && target.querySelector('details.case-values');
    if (caseValues) caseValues.open = true;
    if (verification && !bulkOperation) refreshGlobalReadingState();
    updateStickyOffset();
    if (scroll) scrollTargetIntoView(target);
    return true;
  };
  const handleHashLink = event => {
    const link = event.target?.closest?.('a[href^="#"]');
    if (!link) return;
    const hash = link.getAttribute('href');
    if (!hash || hash === '#' || !resolveHashTarget(hash)) return;
    event.preventDefault();
    revealHash(hash, false);
    if (window.history?.pushState) window.history.pushState(null, '', hash); else window.location.hash = hash;
    const target = resolveHashTarget(hash);
    if (target) scrollTargetIntoView(target);
  };
  const updateStickyOffset = () => {
    const toolbar = document.querySelector('[data-ac-toolbar]');
    const rootStyle = document.documentElement.style;
    rootStyle.setProperty('--global-ac-toolbar-height', `${toolbar?.getBoundingClientRect().height || 0}px`);
    const identity = activeAcCard()?.querySelector('[data-ac-identity]');
    rootStyle.setProperty('--active-ac-identity-height', `${identity?.getBoundingClientRect().height || 0}px`);
  };
  let activeInformation = null;
  const informationParts = wrapper => ({
    button: wrapper?.querySelector('[data-info-button]'),
    popover: wrapper?.querySelector('[data-info-popover]')
  });
  const positionInformation = wrapper => {
    const { popover } = informationParts(wrapper);
    if (!popover || popover.hidden) return;
    const wrapperRect = wrapper.getBoundingClientRect();
    const viewportWidth = window.innerWidth || document.documentElement.clientWidth || 1024;
    const gap = 12;
    const popoverWidth = popover.getBoundingClientRect().width || Math.min(480, viewportWidth - gap * 2);
    const rightSafeOffset = viewportWidth - gap - wrapperRect.left - popoverWidth;
    const leftSafeOffset = gap - wrapperRect.left;
    const left = Math.min(Math.max(0, leftSafeOffset), rightSafeOffset);
    popover.style.left = `${left}px`;
  };
  const closeInformation = wrapper => {
    const { button, popover } = informationParts(wrapper);
    if (!button || !popover) return;
    popover.hidden = true;
    popover.style.left = '';
    button.setAttribute('aria-expanded', 'false');
    delete wrapper.dataset.infoOpen;
    delete wrapper.dataset.infoPinned;
    if (activeInformation === wrapper) activeInformation = null;
  };
  const openInformation = (button, pinned = false) => {
    const wrapper = button?.closest?.('[data-info-wrapper]');
    if (!wrapper) return;
    if (activeInformation && activeInformation !== wrapper) closeInformation(activeInformation);
    const { popover } = informationParts(wrapper);
    if (!popover) return;
    popover.hidden = false;
    wrapper.dataset.infoOpen = 'true';
    if (pinned) wrapper.dataset.infoPinned = 'true';
    button.setAttribute('aria-expanded', 'true');
    activeInformation = wrapper;
    positionInformation(wrapper);
  };
  const installInformationControls = () => {
    document.querySelectorAll('[data-info-wrapper]').forEach(wrapper => {
      const { button } = informationParts(wrapper);
      if (!button) return;
      const enter = () => {
        wrapper.dataset.infoHovered = 'true';
        openInformation(button);
      };
      const leave = () => {
        wrapper.dataset.infoHovered = 'false';
        if (wrapper.dataset.infoPinned !== 'true' && document.activeElement !== button) {
          closeInformation(wrapper);
        }
      };
      ['mouseenter', 'pointerenter'].forEach(type => wrapper.addEventListener(type, enter));
      ['mouseleave', 'pointerleave'].forEach(type => wrapper.addEventListener(type, leave));
      button.addEventListener('focus', () => openInformation(button));
      button.addEventListener('blur', () => {
        if (wrapper.dataset.infoPinned !== 'true' && wrapper.dataset.infoHovered !== 'true') {
          closeInformation(wrapper);
        }
      });
      button.addEventListener('click', event => {
        event.stopPropagation();
        if (wrapper.dataset.infoPinned === 'true') closeInformation(wrapper);
        else openInformation(button, true);
      });
    });
    document.addEventListener('click', event => {
      if (activeInformation && !activeInformation.contains(event.target)) closeInformation(activeInformation);
    });
    document.addEventListener('keydown', event => {
      if (event.key !== 'Escape' || !activeInformation) return;
      closeInformation(activeInformation);
      event.preventDefault();
    });
    window.addEventListener('resize', () => {
      if (activeInformation) positionInformation(activeInformation);
    });
  };
  document.getElementById('skip-link').textContent = t('shell.skipLink');
  document.getElementById('outline').setAttribute('aria-label', t('shell.outline'));
  if (!review && !verification) throw new Error('Unsupported ToppleCat report projection.');
  review ? reviewPage() : verificationPage();
  mutationTechnicalCoordinates();
  if (verification) {
    const statuses = new Set(); const query = document.getElementById('case-query');
    const applyCaseFilters = () => document.querySelectorAll('[data-case-id]').forEach(item => {
      const queryMatch = !query.value.trim() || item.dataset.search.includes(query.value.trim().toLowerCase());
      const statusMatch = !statuses.size || statuses.has(item.dataset.caseStatus);
      item.hidden = !(queryMatch && statusMatch);
    });
    query.addEventListener('input', applyCaseFilters);
    document.querySelectorAll('[data-status-filter]').forEach(button => button.addEventListener('click', () => {
      const status = button.dataset.statusFilter; statuses.has(status) ? statuses.delete(status) : statuses.add(status);
      button.setAttribute('aria-pressed', String(statuses.has(status))); applyCaseFilters();
    }));
    document.querySelectorAll('details[data-lazy-case]').forEach(details => details.addEventListener('toggle', () => {
      if (!details.open || details.dataset.loaded === 'true') return;
      materializeCase(details);
    }));
    document.querySelectorAll('[data-ac-toggle]').forEach(button => button.addEventListener('click', () => {
      const card = button.closest('.ac-card');
      if (!card) return;
      setActiveAc(card);
      const anchor = captureAnchor(card);
      setAcExpanded(card, button.getAttribute('aria-expanded') !== 'true');
      restoreAnchor(anchor);
      focusWithoutScroll(button);
      if (!bulkOperation) refreshGlobalReadingState();
    }));
    const globalControl = globalReadingControl();
    if (globalControl) globalControl.addEventListener('click', () => {
      if (bulkOperation) {
        stopBulkExpansion();
        return;
      }
      if (acCards().length && acCards().every(card => card.dataset.expanded === 'true')) {
        collapseAllAcReaders();
      } else {
        expandAllAcReaders();
      }
    });
    const updateActiveFromViewport = () => {
      const toolbarHeight = document.querySelector('[data-ac-toolbar]')?.getBoundingClientRect().height || 0;
      const marker = toolbarHeight + 24;
      const candidate = acCards().find(card => {
        const rect = card.getBoundingClientRect();
        return rect.top <= marker && rect.bottom > marker;
      });
      if (candidate) setActiveAc(candidate);
    };
    window.addEventListener('scroll', updateActiveFromViewport, { passive: true });
    window.addEventListener('resize', updateStickyOffset);
    updateStickyOffset();
    if (typeof ResizeObserver === 'function') {
      const toolbar = document.querySelector('[data-ac-toolbar]');
      const resizeObserver = new ResizeObserver(updateStickyOffset);
      if (toolbar) resizeObserver.observe(toolbar);
      document.querySelectorAll('[data-ac-identity]').forEach(identity => resizeObserver.observe(identity));
    }
    acCards().filter(card => card.dataset.operationBacked === 'true').forEach(card => setAcExpanded(card, true));
    refreshGlobalReadingState();
    document.querySelectorAll('.discarded-inputs').forEach(container => {
      const items = [...container.querySelectorAll('[data-discard-item]')]; const size = 25; let page = 0;
      const pageCount = Math.max(1, Math.ceil(items.length / size)); const label = container.querySelector('[data-discard-page]');
      const render = () => { items.forEach((item, index) => { item.hidden = Math.floor(index / size) !== page; }); label.textContent = t('property.page', page + 1, pageCount); container.querySelector('[data-discard-prev]').disabled = page === 0; container.querySelector('[data-discard-next]').disabled = page === pageCount - 1; };
      container.querySelector('[data-discard-prev]').addEventListener('click', () => { if (page > 0) { page -= 1; render(); } });
      container.querySelector('[data-discard-next]').addEventListener('click', () => { if (page + 1 < pageCount) { page += 1; render(); } });
      render();
    });
  }
  document.addEventListener('click', handleHashLink);
  window.addEventListener('hashchange', () => revealHash(window.location.hash, true));
  if (window.location.hash) revealHash(window.location.hash, true);
  installInformationControls();
})();
