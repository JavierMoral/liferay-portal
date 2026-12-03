/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.headless.admin.fragment.internal.exportimport.data.handler.test;

import com.liferay.arquillian.extension.junit.bridge.junit.Arquillian;
import com.liferay.depot.constants.DepotConstants;
import com.liferay.depot.model.DepotEntry;
import com.liferay.depot.service.DepotEntryLocalService;
import com.liferay.document.library.kernel.model.DLFileEntry;
import com.liferay.document.library.kernel.model.DLFolder;
import com.liferay.document.library.kernel.service.DLAppLocalService;
import com.liferay.document.library.kernel.service.DLFileEntryLocalService;
import com.liferay.document.library.kernel.service.DLFolderLocalService;
import com.liferay.exportimport.kernel.lar.ExportImportDateUtil;
import com.liferay.exportimport.kernel.lar.ExportImportHelperUtil;
import com.liferay.exportimport.kernel.lar.ExportImportThreadLocal;
import com.liferay.exportimport.kernel.lar.PortletDataHandlerControl;
import com.liferay.exportimport.kernel.lar.PortletDataHandlerKeys;
import com.liferay.exportimport.test.util.exportimport.data.handler.BaseSiteBatchEnginePortletDataHandlerTestCase;
import com.liferay.fragment.constants.FragmentConstants;
import com.liferay.fragment.constants.FragmentPortletKeys;
import com.liferay.fragment.model.FragmentCollection;
import com.liferay.fragment.model.FragmentEntry;
import com.liferay.fragment.service.FragmentCollectionLocalService;
import com.liferay.fragment.service.FragmentEntryLocalService;
import com.liferay.headless.admin.fragment.dto.v1_0.FragmentSet;
import com.liferay.petra.function.transform.TransformUtil;
import com.liferay.petra.string.StringBundler;
import com.liferay.portal.kernel.model.Group;
import com.liferay.portal.kernel.model.Portlet;
import com.liferay.portal.kernel.repository.model.Folder;
import com.liferay.portal.kernel.service.ServiceContext;
import com.liferay.portal.kernel.test.rule.AggregateTestRule;
import com.liferay.portal.kernel.test.util.FeatureFlagTestUtil;
import com.liferay.portal.kernel.test.util.RandomTestUtil;
import com.liferay.portal.kernel.test.util.ServiceContextTestUtil;
import com.liferay.portal.kernel.test.util.TestPropsValues;
import com.liferay.portal.kernel.util.HashMapBuilder;
import com.liferay.portal.kernel.workflow.WorkflowConstants;
import com.liferay.portal.test.rule.FeatureFlag;
import com.liferay.portal.test.rule.FeatureFlags;
import com.liferay.portal.test.rule.Inject;
import com.liferay.portal.test.rule.LiferayIntegrationTestRule;

import java.util.Date;
import java.util.List;
import java.util.Map;

import org.junit.Assert;
import org.junit.ClassRule;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;

/**
 * @author Javier Moral
 */
@FeatureFlags(
	featureFlags = {@FeatureFlag("LPD-39244"), @FeatureFlag("LPD-57283")}
)
@RunWith(Arquillian.class)
public class DesignLibraryFragmentSetBatchEnginePortletDataHandlerTest
	extends BaseSiteBatchEnginePortletDataHandlerTestCase {

	@ClassRule
	@Rule
	public static final AggregateTestRule aggregateTestRule =
		new LiferayIntegrationTestRule();

	@Test
	public void testExportImportFourEntities() throws Exception {
		Group group = getGroup();

		String fragmentSetERC = RandomTestUtil.randomString();

		FragmentCollection fragmentCollection = _addFragmentCollection(
			fragmentSetERC, group.getGroupId());

		String fragmentERC = RandomTestUtil.randomString();

		_addFragmentEntry(fragmentERC, fragmentCollection, group.getGroupId());

		String resourceFolderERC = RandomTestUtil.randomString();

		DLFolder resourcesDLFolder = _dlFolderLocalService.getDLFolder(
			fragmentCollection.getResourcesFolderId(true));

		Folder folder = _dlAppLocalService.addFolder(
			resourceFolderERC, TestPropsValues.getUserId(),
			resourcesDLFolder.getRepositoryId(),
			resourcesDLFolder.getFolderId(), "images", "",
			_getServiceContext(group.getGroupId()));

		String resourceFileERC = RandomTestUtil.randomString();

		_dlAppLocalService.addFileEntry(
			resourceFileERC, TestPropsValues.getUserId(),
			resourcesDLFolder.getRepositoryId(), folder.getFolderId(),
			"logo.txt", "text/plain", "logo".getBytes(), null, null, null,
			_getServiceContext(group.getGroupId()));

		exportImport(null, _getParameterMap(), null);

		Group targetGroup = getTargetGroup();

		Assert.assertTrue(hasEntry(fragmentSetERC, targetGroup.getGroupId()));
		Assert.assertNotNull(
			_fragmentEntryLocalService.
				fetchFragmentEntryByExternalReferenceCode(
					fragmentERC, targetGroup.getGroupId()));

		DLFolder dlFolder =
			_dlFolderLocalService.fetchDLFolderByExternalReferenceCode(
				resourceFolderERC, targetGroup.getGroupId());

		Assert.assertNotNull(dlFolder);

		DLFileEntry dlFileEntry =
			_dlFileEntryLocalService.fetchFileEntryByExternalReferenceCode(
				targetGroup.getGroupId(), resourceFileERC);

		Assert.assertNotNull(dlFileEntry);
		Assert.assertEquals(dlFolder.getFolderId(), dlFileEntry.getFolderId());
	}

	@Test
	public void testGetExportablePortlets() throws Exception {
		Group group = getGroup();

		Assert.assertTrue(hasFragmentPortlet(group.getGroupId()));

		DepotEntry depotEntry = _depotEntryLocalService.addDepotEntry(
			RandomTestUtil.randomLocaleStringMap(),
			RandomTestUtil.randomLocaleStringMap(),
			DepotConstants.TYPE_ASSET_LIBRARY,
			ServiceContextTestUtil.getServiceContext());

		Assert.assertFalse(hasFragmentPortlet(depotEntry.getGroupId()));
	}

	@FeatureFlag(enable = false, value = "LPD-57283")
	@Test
	public void testGetExportablePortletsWithFeatureFlagDisabled()
		throws Exception {

		Group group = getGroup();

		Assert.assertFalse(hasFragmentPortlet(group.getGroupId()));
	}

	@Override
	@Test
	public void testPrepareManifestSummary() throws Exception {
		ExportImportThreadLocal.setPortletExportInProcess(true);

		try {
			super.testPrepareManifestSummary();
		}
		finally {
			ExportImportThreadLocal.setPortletExportInProcess(false);
		}
	}

	@Override
	protected void addEntry(String externalReferenceCode, long groupId)
		throws Exception {

		_addFragmentCollection(externalReferenceCode, groupId);
	}

	@Override
	protected Group addGroup() throws Exception {
		FeatureFlagTestUtil.invokeFeatureFlagListeners(
			TestPropsValues.getCompanyId(), true, "LPD-39244");
		FeatureFlagTestUtil.invokeFeatureFlagListeners(
			TestPropsValues.getCompanyId(), true, "LPD-57283");

		DepotEntry depotEntry = _depotEntryLocalService.addDepotEntry(
			RandomTestUtil.randomLocaleStringMap(),
			RandomTestUtil.randomLocaleStringMap(),
			DepotConstants.TYPE_DESIGN_LIBRARY,
			ServiceContextTestUtil.getServiceContext());

		return depotEntry.getGroup();
	}

	@Override
	protected void deleteEntry(String externalReferenceCode, long groupId)
		throws Exception {

		_fragmentCollectionLocalService.deleteFragmentCollection(
			_getFragmentCollection(externalReferenceCode, groupId));
	}

	@Override
	protected long getCreatorUserId(String externalReferenceCode, long groupId)
		throws Exception {

		FragmentCollection fragmentCollection = _getFragmentCollection(
			externalReferenceCode, groupId);

		return fragmentCollection.getUserId();
	}

	@Override
	protected String getEntityClassName() {
		return FragmentSet.class.getName();
	}

	@Override
	protected long getPrimaryKey(String externalReferenceCode, long groupId)
		throws Exception {

		FragmentCollection fragmentCollection = _getFragmentCollection(
			externalReferenceCode, groupId);

		return fragmentCollection.getFragmentCollectionId();
	}

	@Override
	protected boolean hasEntry(String externalReferenceCode, long groupId) {
		FragmentCollection fragmentCollection =
			_fragmentCollectionLocalService.
				fetchFragmentCollectionByExternalReferenceCode(
					externalReferenceCode, groupId);

		if (fragmentCollection == null) {
			return false;
		}

		return true;
	}

	protected boolean hasFragmentPortlet(long groupId) throws Exception {
		List<Portlet> portlets = ExportImportHelperUtil.getExportablePortlets(
			TestPropsValues.getCompanyId(), false, groupId);

		List<String> rootPortletIds = TransformUtil.transform(
			portlets, Portlet::getRootPortletId);

		return rootPortletIds.contains(FragmentPortletKeys.FRAGMENT);
	}

	@Override
	protected boolean supportsComments() {
		return false;
	}

	@Override
	protected boolean supportsEmptyEntries() {
		return false;
	}

	@Override
	protected boolean supportsPermissions() {
		return false;
	}

	@Override
	protected void updateCreatorUserId(
			String externalReferenceCode, long groupId, long userId)
		throws Exception {

		FragmentCollection fragmentCollection = _getFragmentCollection(
			externalReferenceCode, groupId);

		fragmentCollection.setUserId(userId);

		_fragmentCollectionLocalService.updateFragmentCollection(
			fragmentCollection);
	}

	@Override
	protected void updateEntry(String externalReferenceCode, long groupId)
		throws Exception {

		FragmentCollection fragmentCollection = _getFragmentCollection(
			externalReferenceCode, groupId);

		_fragmentCollectionLocalService.updateFragmentCollection(
			fragmentCollection.getFragmentCollectionId(),
			RandomTestUtil.randomString(), RandomTestUtil.randomString());
	}

	@Override
	protected void updateModifiedDate(
			String externalReferenceCode, long groupId, Date modifiedDate)
		throws Exception {

		FragmentCollection fragmentCollection = _getFragmentCollection(
			externalReferenceCode, groupId);

		fragmentCollection.setModifiedDate(modifiedDate);

		_fragmentCollectionLocalService.updateFragmentCollection(
			fragmentCollection);
	}

	private FragmentCollection _addFragmentCollection(
			String externalReferenceCode, long groupId)
		throws Exception {

		return _fragmentCollectionLocalService.addFragmentCollection(
			externalReferenceCode, TestPropsValues.getUserId(), groupId,
			RandomTestUtil.randomString(), RandomTestUtil.randomString(),
			_getServiceContext(groupId));
	}

	private FragmentEntry _addFragmentEntry(
			String externalReferenceCode, FragmentCollection fragmentCollection,
			long groupId)
		throws Exception {

		return _fragmentEntryLocalService.addFragmentEntry(
			externalReferenceCode, TestPropsValues.getUserId(), groupId,
			fragmentCollection.getFragmentCollectionId(),
			RandomTestUtil.randomString(), RandomTestUtil.randomString(), "",
			"<div>test</div>", "", false, "{\"fieldSets\": []}", null, 0, false,
			false, FragmentConstants.TYPE_COMPONENT, null,
			WorkflowConstants.STATUS_APPROVED, _getServiceContext(groupId));
	}

	private FragmentCollection _getFragmentCollection(
			String externalReferenceCode, long groupId)
		throws Exception {

		return _fragmentCollectionLocalService.
			getFragmentCollectionByExternalReferenceCode(
				externalReferenceCode, groupId);
	}

	private Map<String, String[]> _getParameterMap() {
		HashMapBuilder.HashMapWrapper<String, String[]> hashMapWrapper =
			HashMapBuilder.put(
				ExportImportDateUtil.RANGE,
				new String[] {ExportImportDateUtil.RANGE_ALL}
			).put(
				PortletDataHandlerKeys.DATA_STRATEGY,
				new String[] {PortletDataHandlerKeys.DATA_STRATEGY_MIRROR}
			).put(
				PortletDataHandlerKeys.PORTLET_DATA,
				new String[] {Boolean.TRUE.toString()}
			).put(
				PortletDataHandlerKeys.PORTLET_DATA + "_" +
					FragmentPortletKeys.FRAGMENT,
				new String[] {Boolean.TRUE.toString()}
			);

		for (String key : _KEYS) {
			hashMapWrapper.put(
				PortletDataHandlerControl.getNamespacedName(
					FragmentPortletKeys.FRAGMENT,
					StringBundler.concat(
						"com.liferay.headless.admin.fragment.internal.",
						"resource.v1_0.", key, "ResourceImpl")),
				new String[] {Boolean.TRUE.toString()});
		}

		return hashMapWrapper.build();
	}

	private ServiceContext _getServiceContext(long groupId) throws Exception {
		return ServiceContextTestUtil.getServiceContext(
			groupId, TestPropsValues.getUserId());
	}

	private static final String[] _KEYS = {
		"Fragment", "FragmentSet", "ResourceFile", "ResourceFolder"
	};

	@Inject
	private DepotEntryLocalService _depotEntryLocalService;

	@Inject
	private DLAppLocalService _dlAppLocalService;

	@Inject
	private DLFileEntryLocalService _dlFileEntryLocalService;

	@Inject
	private DLFolderLocalService _dlFolderLocalService;

	@Inject
	private FragmentCollectionLocalService _fragmentCollectionLocalService;

	@Inject
	private FragmentEntryLocalService _fragmentEntryLocalService;

}