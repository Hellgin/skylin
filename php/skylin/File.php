<?php
	require_once "Component.php";
	class File extends Component
	{
		private $afterValueChangeE;
		private $editableE = 'return $this->r()->isUpdateable($this->c("col"));';
		private $uploadRenderedE = 'return true;';
		private $downloadRenderedE = 'return $this->r()->getValue($this->c("col"))->size() > 0;';
		private $downloadText = 'download';
		private $uploadText = 'upload';
		
		public function __construct($autoSet = null,$autoSetName = null,$rowVarName = null)
		{
			parent::__construct();
			if ($autoSet != null)
			{
				$this->setProp("col",$autoSet);
			}
			if ($rowVarName != null)
			{
				$this->setRowVarName($rowVarName);
			}
			if ($autoSet != null)
			{
				$this->setProp("col_name",$autoSetName);
			}
		}
		
		function render()
		{
			$this->autoDetermineTableCol();
			if (!is_null($this->editableE) && !eval($this->editableE))
			{
				$dis = 'disabled';
			}
			if (eval($this->downloadRenderedE))
			{
				$download = '<button id='.$this->getFullId().'_download class="sky-file_download" style="background-image:url(skylin/images/download.png)">'.$this->downloadText.'</button></a>';
			}
			if (eval($this->uploadRenderedE))
			{
				$upload = '<button class="sky-file_upload_trigger" style="background-image:url(skylin/images/upload.png)" '.$dis.'>'.$this->uploadText.'</button>';
			}

			return '<div id='.$this->getFullId().' urltodownload= "">
					<input type=file class="sky-file_upload" value="upload file" style="display:none">
					'.$upload.'
					'.$download.'
					</div>';
		}
		
		function fileChange($linkId,$fileLocation,$fileName)
		{
			$this->setContextParam('row',$this->r()->getView()->getRowByLinkId($linkId));
			if (!$this->getRendered() || (!is_null($this->editableE) && !eval($this->editableE)) || !eval($this->uploadRenderedE))
			{
				return;
			}

			//Response::info($_FILES['FILE_UPLOAD_FILE']['tmp_name']);
			//Response::info($_FILES['FILE_UPLOAD_FILE']['name']);
			
			$error = $this->r()->setFileFromFrontEnd($this->c('col'),$_FILES['FILE_UPLOAD_FILE']['tmp_name'],$this->c('col_name'),$_FILES['FILE_UPLOAD_FILE']['name']);
			if ($error != null)
			{
				Response::error($error);//make a red box around the componant instead. Like TextFields
			}
			$this->refreshInRow($this->r());
			if ($this->afterValueChangeE != null)
			{
				eval($this->afterValueChangeE);
			}
		}
		
		function download($linkId)
		{
			$this->setContextParam('row',$this->r()->getView()->getRowByLinkId($linkId));
			if (!$this->getRendered() || !eval($this->downloadRenderedE))
			{
				return;
			}
			Response::addMessage('setattr',$this->getFullId().",urltodownload,".$this->r()->getValue($this->c("col"))->getUrl($this->r()->getValue($this->c("col_name"))));
		}
		
		function afterValueChangeE($e)
		{
			$this->afterValueChangeE = Expression::toExpression($e);
			return $this;
		}
		
		
		function setEditableE($e)
		{
			$this->editableE = Expression::toExpression($e);
			return $this;
		}
		
		function setUploadRenderedE($e)
		{
			$this->uploadRenderedE = Expression::toExpression($e);
			return $this;
		}
		
		function setUploadRendered($v)
		{
			$this->uploadRenderedE = Expression::flag($v);
			return $this;
		}
		
		function setDownloadRenderedE($e)
		{
			$this->downloadRenderedE = Expression::toExpression($e);
			return $this;
		}
		
		function setDownloadRendered($v)
		{
			$this->downloadRenderedE = Expression::flag($v);
			return $this;
		}
		
		function setDownloadText($text)
		{
			$this->downloadText = $text;
			return $this;
		}
		
		function setUploadText($text)
		{
			$this->uploadText = $text;
			return $this;
		}
	}
	
	if (isset ($_POST['FILE_UPLOAD']) && isset($_FILES['FILE_UPLOAD_FILE']))
	{
		require "InitRequest.php"; 
		
		$s = explode('x',$_POST['FILE_UPLOAD'],4);
		Application::getApplication($s[1])->getComponent($s[2])->fileChange($s[3],$_FILES['FILE_UPLOAD_FILE']['tmp_name'],$_FILES['FILE_UPLOAD_FILE']['name']);
		Response::send();
	}
	if (isset ($_POST['FILE_DOWNLOAD']))
	{
		require "InitRequest.php"; 
		
		$s = explode('x',$_POST['FILE_DOWNLOAD'],4);
		Application::getApplication($s[1])->getComponent($s[2])->download($s[3]);
		Response::send();
	}
?>